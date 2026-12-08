package com.localchat.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

private val Accent = Color(0xFF7C5CFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent, background = Color(0xFF0E0E12), surface = Color(0xFF1A1A21),
                    surfaceVariant = Color(0xFF26262F), onBackground = Color.White, onSurface = Color.White
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val vm: MainViewModel = viewModel()
                    if (vm.showSetup) SetupScreen(vm) else ChatScreen(vm)
                }
            }
        }
    }
}

@Composable
fun SetupScreen(vm: MainViewModel) {
    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importChat(uri)
    }
    val pickDir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.importImageModel(uri)
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Local Chat", fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("Everything runs on your phone, with no internet and no account. " +
            "Pick the model files you downloaded.", color = Color.White.copy(alpha = .7f))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. Chat + photo model", fontWeight = FontWeight.SemiBold)
                Text("The Gemma 3n .task file (about 3 GB). Copying it in takes a few minutes.", fontSize = 13.sp)
                Button(onClick = { pickModel.launch(arrayOf("*/*")) }, enabled = !vm.busy) {
                    Text(if (vm.chatReady) "Choose a different file" else "Choose model file")
                }
                if (vm.chatReady) Text("Loaded", color = Accent, fontWeight = FontWeight.Bold)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. Image generation model (optional)", fontWeight = FontWeight.SemiBold)
                Text("The folder of converted Stable Diffusion 1.5 files (see README).", fontSize = 13.sp)
                Button(onClick = { pickDir.launch(null) }, enabled = !vm.busy) { Text("Choose model folder") }
                if (vm.imageModelPresent) Text("Installed", color = Accent, fontWeight = FontWeight.Bold)
            }
        }
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (vm.status.isNotEmpty()) Text(vm.status, fontSize = 13.sp)
        if (vm.chatReady) Button(onClick = { vm.showSetup = false }, modifier = Modifier.fillMaxWidth()) {
            Text("Start chatting")
        }
    }
}

@Composable
fun ChatScreen(vm: MainViewModel) {
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.attach(uri)
    }
    LaunchedEffect(vm.messages.size, vm.messages.lastOrNull()?.text) {
        if (vm.messages.isNotEmpty()) list.animateScrollToItem(vm.messages.lastIndex)
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Local Chat", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.newChat() }) { Text("New chat") }
            TextButton(onClick = { vm.showSetup = true }) { Text("Models") }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = list,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.messages.isEmpty()) item {
                Text("Ask anything, tap + to add a photo and ask about it, or switch on Draw to generate an image.",
                    Modifier.padding(24.dp), color = Color.White.copy(alpha = .55f))
            }
            items(vm.messages) { Bubble(it) }
        }
        if (vm.status.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(vm.status, fontSize = 13.sp, color = Color.White.copy(alpha = .7f))
            }
        }
        vm.pending?.let { bmp ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(bmp.asImageBitmap(), null, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                Text("  Photo attached", Modifier.weight(1f), fontSize = 13.sp)
                TextButton(onClick = { vm.pending = null }) { Text("Remove") }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("+", fontSize = 28.sp, color = Accent, modifier = Modifier.clickable {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }.padding(horizontal = 12.dp))
            FilterChip(selected = vm.imageMode, onClick = { vm.imageMode = !vm.imageMode }, label = { Text("Draw") })
            Spacer(Modifier.width(6.dp))
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), maxLines = 4,
                placeholder = { Text(if (vm.imageMode) "Describe an image to generate" else "Message") }
            )
            TextButton(onClick = { vm.send(input); input = "" }, enabled = !vm.busy) { Text("Send") }
        }
    }
}

@Composable
fun Bubble(m: Msg) {
    val mine = m.fromUser
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(18.dp))
                .background(if (mine) Accent else MaterialTheme.colorScheme.surfaceVariant).padding(10.dp)
        ) {
            m.image?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
                if (m.text.isNotEmpty()) Spacer(Modifier.height(6.dp))
            }
            if (m.text.isNotEmpty()) Text(m.text) else if (m.image == null) Text("...")
        }
    }
}
