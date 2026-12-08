package com.localchat.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

data class Msg(val fromUser: Boolean, val text: String, val image: Bitmap? = null)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = AiEngine(app)
    private val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val resolver get() = getApplication<Application>().contentResolver

    val messages = mutableStateListOf<Msg>()
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)
    var chatReady by mutableStateOf(false)
    var imageModelPresent by mutableStateOf(engine.hasImageModel())
    var imageMode by mutableStateOf(false)
    var pending by mutableStateOf<Bitmap?>(null)
    var showSetup by mutableStateOf(!engine.hasChatModel())

    init {
        if (engine.hasChatModel()) viewModelScope.launch { busy = true; loadChat(); busy = false }
    }

    private suspend fun loadChat() {
        status = "Loading chat model (can take up to a minute)..."
        try {
            withContext(worker) { engine.loadChat() }
            chatReady = true
            status = ""
        } catch (t: Throwable) {
            chatReady = false
            showSetup = true
            status = "Could not load the model: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    /* ---------------- setup ---------------- */

    fun importChat(uri: Uri) {
        viewModelScope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    engine.chatDir.mkdirs()
                    val total = DocumentFile.fromSingleUri(getApplication(), uri)?.length() ?: 0L
                    var done = 0L
                    var lastShown = 0L
                    resolver.openInputStream(uri)?.use { input ->
                        engine.chatFile.outputStream().use { out ->
                            val buf = ByteArray(1 shl 20)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (done - lastShown > 50L shl 20) {
                                    lastShown = done
                                    status = "Copying model... ${done shr 20} / ${total shr 20} MB"
                                }
                            }
                        }
                    } ?: error("Could not read the file")
                }
                loadChat()
            } catch (t: Throwable) {
                status = "Import failed: ${t.message ?: t.javaClass.simpleName}"
            }
            busy = false
        }
    }

    fun importImageModel(tree: Uri) {
        viewModelScope.launch {
            busy = true
            status = "Copying image model..."
            try {
                withContext(worker) { engine.closeImage() }
                withContext(Dispatchers.IO) {
                    val root = DocumentFile.fromTreeUri(getApplication(), tree) ?: error("Cannot open folder")
                    engine.imageDir.deleteRecursively()
                    engine.imageDir.mkdirs()
                    copyTree(root, engine.imageDir)
                }
                imageModelPresent = engine.hasImageModel()
                status = if (imageModelPresent) "Image model copied." else "That folder looked empty."
            } catch (t: Throwable) {
                status = "Import failed: ${t.message ?: t.javaClass.simpleName}"
            }
            busy = false
        }
    }

    private fun copyTree(src: DocumentFile, dst: File) {
        for (f in src.listFiles()) {
            val name = f.name ?: continue
            if (f.isDirectory) {
                val d = File(dst, name); d.mkdirs(); copyTree(f, d)
            } else {
                resolver.openInputStream(f.uri)?.use { i ->
                    File(dst, name).outputStream().use { o -> i.copyTo(o, 1 shl 20) }
                }
            }
        }
    }

    /* ---------------- chat ---------------- */

    fun attach(uri: Uri) {
        viewModelScope.launch {
            pending = withContext(Dispatchers.IO) { decode(uri) }
            imageMode = false
        }
    }

    private fun decode(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var s = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / s > 1024) s *= 2
        val o = BitmapFactory.Options().apply { inSampleSize = s }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    }

    fun newChat() {
        if (busy) return
        messages.clear()
        pending = null
        viewModelScope.launch { withContext(worker) { engine.newSession() } }
    }

    fun send(text: String) {
        val t = text.trim()
        if (busy || (t.isEmpty() && pending == null)) return
        val img = pending
        pending = null
        messages += Msg(true, t, if (imageMode) null else img)
        viewModelScope.launch {
            busy = true
            try {
                if (imageMode) generate(t) else chat(t, img)
            } catch (th: Throwable) {
                messages += Msg(false, "Error: ${th.message ?: th.javaClass.simpleName}")
            }
            busy = false
            status = ""
        }
    }

    private suspend fun chat(t: String, img: Bitmap?) {
        if (!chatReady) { messages += Msg(false, "The chat model isn't loaded yet. Open Models."); return }
        messages += Msg(false, "")
        val idx = messages.lastIndex
        status = "Thinking..."
        try {
            withContext(worker) {
                engine.chat(t.ifEmpty { "Describe this image." }, img) { partial ->
                    viewModelScope.launch { messages[idx] = Msg(false, partial) }
                }
            }
        } catch (th: Throwable) {
            // Most likely the conversation got too long: start fresh.
            withContext(worker) { engine.newSession() }
            messages[idx] = Msg(false, "Something went wrong (${th.message ?: "unknown"}). " +
                "I started a fresh conversation, please try again.")
        }
    }

    private suspend fun generate(t: String) {
        if (!engine.hasImageModel()) {
            messages += Msg(false, "No image model installed yet. Open Models and choose the converted image model folder.")
            return
        }
        status = "Generating image (can take a minute or more)..."
        val bmp = withContext(worker) { engine.imagine(t) }
        messages += Msg(false, "", bmp)
    }
}
