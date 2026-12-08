package com.localchat.app

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapExtractor
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.genai.llminference.GraphOptions
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.vision.imagegenerator.ImageGenerator
import com.google.mediapipe.tasks.vision.imagegenerator.ImageGenerator.ImageGeneratorOptions
import java.io.File
import kotlin.random.Random

/** Wraps the two on-device models. Call from ONE background thread only. */
class AiEngine(private val ctx: Context) {
    private var llm: LlmInference? = null
    private var session: LlmInferenceSession? = null
    private var imageGen: ImageGenerator? = null

    val chatDir = File(ctx.filesDir, "chat_model")
    val chatFile = File(chatDir, "model.task")
    val imageDir = File(ctx.filesDir, "image_generator/bins")

    fun hasChatModel() = chatFile.exists()
    fun hasImageModel() = imageDir.exists() && (imageDir.list()?.isNotEmpty() == true)

    /* ---------------- chat + vision ---------------- */

    fun loadChat() {
        session?.close(); llm?.close()
        val opts = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(chatFile.absolutePath)
            .setMaxTokens(2048)
            .setMaxNumImages(1)
            .build()
        llm = LlmInference.createFromOptions(ctx, opts)
        newSession()
    }

    /** Starts a fresh conversation (clears the model's memory of earlier turns). */
    fun newSession() {
        val engine = llm ?: return
        session?.close()
        val so = LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTopK(40)
            .setTemperature(0.8f)
            .setGraphOptions(GraphOptions.builder().setEnableVisionModality(true).build())
            .build()
        session = LlmInferenceSession.createFromOptions(engine, so)
    }

    /** Streams the reply; [onPartial] receives the full reply so far. */
    fun chat(text: String, image: Bitmap?, onPartial: (String) -> Unit) {
        val s = session ?: error("Chat model is not loaded")
        s.addQueryChunk("<start_of_turn>user\n$text")
        if (image != null) s.addImage(BitmapImageBuilder(image).build())
        s.addQueryChunk("<end_of_turn>\n<start_of_turn>model\n")
        val sb = StringBuilder()
        val future = s.generateResponseAsync { partial, _ ->
            sb.append(partial)
            onPartial(sb.toString())
        }
        future.get() // wait until finished (throws if generation failed)
    }

    /* ---------------- image generation ---------------- */

    fun closeImage() { imageGen?.close(); imageGen = null }

    fun imagine(prompt: String, iterations: Int = 20): Bitmap {
        if (imageGen == null) {
            val o = ImageGeneratorOptions.builder()
                .setImageGeneratorModelDirectory(imageDir.absolutePath)
                .build()
            imageGen = ImageGenerator.createFromOptions(ctx, o)
        }
        val result = imageGen!!.generate(prompt, iterations, Random.nextInt(1, 100000))
        return BitmapExtractor.extract(result.generatedImage())
    }
}
