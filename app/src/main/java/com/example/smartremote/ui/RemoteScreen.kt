package com.example.smartremote.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartremote.remote.RemoteCommand

private val Panel = Color(0xFF121D27)
private val Accent = Color(0xFF79F2DC)
private val Muted = Color(0xFFACBBC9)

@Composable
fun RemoteScreen(viewModel: RemoteViewModel) {
    val state by viewModel.state.collectAsState()
    val host = state.selectedDevice?.host
    var showDevices by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var voiceTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var powerTarget by rememberSaveable { mutableStateOf<String?>(null) }
    fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = voiceTarget
        voiceTarget = null
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        if (!state.ready || target == null || target != host) {
            message("TV connection changed. Try again.")
            return@rememberLauncherForActivityResult
        }
        val phrase = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        val spoken = phrase.orEmpty()
        val youtubeQuery = RemoteCommand.youtubeSearchQuery(spoken)
        if (youtubeQuery != null) {
            val search = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", youtubeQuery)
            }
            try {
                context.startActivity(search)
            } catch (_: ActivityNotFoundException) {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/results?search_query=" +
                            Uri.encode(youtubeQuery))))
                } catch (_: ActivityNotFoundException) {
                    message("No app can open YouTube search.")
                }
            }
            return@rememberLauncherForActivityResult
        }
        when (val command = RemoteCommand.fromSpeech(spoken)) {
            null -> message("Try a remote command, or say “search YouTube for …”.")
            RemoteCommand.POWER_OFF -> powerTarget = host
            else -> viewModel.send(command)
        }
    }

    fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a remote command or search YouTube for something")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        voiceTarget = host
        try {
            speech.launch(intent)
        } catch (_: ActivityNotFoundException) {
            voiceTarget = null
            message("No speech recognition app is available.")
        } catch (_: SecurityException) {
            voiceTarget = null
            message("Check microphone access for your speech recognition app.")
        }
    }

    RemotePanel(
        state = state,
        find = {
            showDevices = true
            viewModel.scan()
        },
        retry = viewModel::retryNow,
        power = { powerTarget = host },
        voice = ::listen,
        send = viewModel::send
    )

    if (state.prompt) {
        var code by rememberSaveable(host) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { viewModel.disconnect() },
            icon = { Icon(Icons.Default.Tv, null, tint = Accent) },
            title = { Text("Pair with your TV") },
            text = {
                OutlinedTextField(code, { value ->
                    code = value.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                }, label = { Text("6 characters on TV") }, singleLine = true)
            },
            confirmButton = { Button({ viewModel.submit(code) }, enabled = code.length == 6) { Text("Pair") } },
            dismissButton = { TextButton({ viewModel.disconnect() }) { Text("Cancel") } }
        )
    } else if (showDevices) {
        DevicePicker(state, viewModel) { showDevices = false }
    }

    if (powerTarget != null && powerTarget == host && state.ready) {
        AlertDialog(
            onDismissRequest = { powerTarget = null },
            title = { Text("Turn off the TV?") },
            text = { Text("This sends the TV power toggle. Press again to turn it back on.") },
            confirmButton = {
                Button(onClick = {
                    powerTarget = null
                    viewModel.send(RemoteCommand.POWER_OFF)
                }) { Text("Power off") }
            },
            dismissButton = { TextButton({ powerTarget = null }) { Text("Cancel") } }
        )
    } else if (powerTarget != null) {
        LaunchedEffect(powerTarget) { powerTarget = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevicePicker(state: RemoteUiState, viewModel: RemoteViewModel, onDismiss: () -> Unit) {
    val picker by viewModel.picker.collectAsState()
    var ip by rememberSaveable { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }
    fun dismiss() {
        viewModel.dismissPicker()
        onDismiss()
    }
    ModalBottomSheet(
        onDismissRequest = { dismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Panel,
        contentColor = Color.White
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (state.selectedDevice == null) "Find your TV" else "TV connections", Modifier.weight(1f), fontSize = 23.sp, fontWeight = FontWeight.Bold)
                IconButton({ dismiss() }) { Icon(Icons.Default.Close, "Close") }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Connect your phone and Android TV to the same Wi-Fi network.",
                    color = Muted, style = MaterialTheme.typography.bodyMedium)
                state.selectedDevice?.let { current ->
                    Row(Modifier.fillMaxWidth().background(Color(0xFF18323A), RoundedCornerShape(18.dp))
                        .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Tv, null, tint = Accent)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(current.name, fontWeight = FontWeight.Bold)
                            Text(state.status, color = Accent, fontSize = 13.sp)
                        }
                        TextButton({
                            dismiss()
                            viewModel.disconnect()
                        }) { Text("Disconnect", color = Color(0xFFFF9397)) }
                    }
                }
                viewModel.savedDevice?.takeIf { it.host != state.selectedDevice?.host || reset }?.let { saved ->
                    OutlinedButton(
                        onClick = {
                            dismiss()
                            viewModel.select(saved, reset)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Default.History, null, tint = Accent)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Last connected TV", color = Accent)
                            Text(if (saved.name == saved.host) saved.host else "${saved.name} · ${saved.host}", color = Muted)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = Muted)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Nearby TVs",
                        Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    if (picker.isScanning) CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp),
                        color = Accent, strokeWidth = 2.dp)
                    else TextButton(viewModel::scan) {
                        Icon(Icons.Default.Refresh, null, Modifier.size(18.dp), tint = Accent)
                        Text(" Scan again", color = Accent)
                    }
                }
                if (picker.devices.isEmpty()) {
                    Text(picker.status, color = Muted, style = MaterialTheme.typography.bodyMedium)
                }
                picker.devices.forEach { device ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF22323F)).clickable {
                            dismiss()
                            viewModel.select(device, reset)
                        }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Tv, null, tint = Accent)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(device.name, fontWeight = FontWeight.SemiBold)
                            Text(device.endpoint, color = Muted, fontSize = 13.sp)
                        }
                        Icon(Icons.Default.ChevronRight, null, tint = Muted)
                    }
                }
                HorizontalDivider(color = Muted.copy(alpha = .2f))
                OutlinedButton({ manual = !manual }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Icon(Icons.Default.Keyboard, null, tint = Accent)
                    Spacer(Modifier.width(8.dp))
                    Text("Enter TV IP address", color = Accent)
                    Icon(if (manual) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = Accent)
                }
                if (manual) {
                    val valid = android.util.Patterns.IP_ADDRESS.matcher(ip).matches()
                    fun connectByIp() {
                        if (!valid) return
                        dismiss()
                        viewModel.select(com.example.smartremote.model.TvDevice(ip, ip, 6466), reset)
                    }
                    OutlinedTextField(ip, { ip = it.trim() }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("TV IP address") },
                        placeholder = { Text("192.168.1.20") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { connectByIp() }))
                    Button({ connectByIp() }, Modifier.fillMaxWidth(), enabled = valid) {
                        Text("Connect by IP")
                    }
                }
                Row(Modifier.fillMaxWidth().toggleable(reset, role = Role.Checkbox) { reset = it }
                    .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(reset, null)
                    Text("Pair again over Wi-Fi", Modifier.padding(start = 12.dp), color = Muted)
                }
            }
        }
    }
}
