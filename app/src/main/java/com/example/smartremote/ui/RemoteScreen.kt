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
import com.example.smartremote.touchpad.TouchpadClient
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var showMedia by rememberSaveable { mutableStateOf(false) }
    var protection by rememberSaveable { mutableStateOf(false) }
    var showKeyboard by rememberSaveable { mutableStateOf(false) }
    var showApps by rememberSaveable { mutableStateOf(false) }
    var showTouchpadSetup by rememberSaveable { mutableStateOf(false) }
    var touchClient by remember { mutableStateOf<TouchpadClient?>(null) }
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
            viewModel.launchApp("https://www.youtube.com/results?search_query=" + Uri.encode(youtubeQuery))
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

    LaunchedEffect(state.error) {
        state.error?.let { message(it); viewModel.clearError() }
    }
    DisposableEffect(touchClient) {
        val client = touchClient
        onDispose { client?.close() }
    }
    LaunchedEffect(host, state.ready) {
        if (!state.ready) {
            showKeyboard = false
            showApps = false
            showTouchpadSetup = false
            touchClient = null
        }
    }
    if (protection) {
        fun openProtection(calls: Boolean) {
            protection = false
            context.startActivity(Intent(context, com.example.smartremote.adshield.MainActivity::class.java)
                .putExtra("calls", calls))
        }
        AlertDialog(onDismissRequest = { protection = false }, title = { Text("Phone protection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("These settings apply to this phone. Set up TV filtering on the TV.")
                    Button({ openProtection(false) }, Modifier.fillMaxWidth()) { Text("Ad & tracker filtering") }
                    OutlinedButton({ openProtection(true) }, Modifier.fillMaxWidth()) { Text("Spam call protection") }
                }
            }, confirmButton = { TextButton({ protection = false }) { Text("Close") } })
    }

    if (showMedia) {
        MediaScreen(state.ready, viewModel::send) { showMedia = false }
    } else if (touchClient != null) {
        TouchpadScreen(touchClient!!, onClose = { touchClient?.close(); touchClient = null },
            sendBack = { viewModel.send(RemoteCommand.BACK) }, sendHome = { viewModel.send(RemoteCommand.HOME) })
    } else RemotePanel(
        state = state,
        find = {
            showDevices = true
            viewModel.scan()
        },
        retry = viewModel::retryNow,
        power = { powerTarget = host },
        voice = ::listen,
        keyboard = { showKeyboard = true },
        apps = { showApps = true },
        touchpad = { showTouchpadSetup = true },
        media = { showMedia = true },
        protection = { protection = true },
        send = viewModel::send
    )

    if (showTouchpadSetup && !state.prompt && !showDevices) {
        val hostInput = host.orEmpty()
        var pinInput by remember(host) { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        var connecting by remember { mutableStateOf(false) }
        val pairingScope = rememberCoroutineScope()
        AlertDialog(
            onDismissRequest = { showTouchpadSetup = false },
            title = { Text("Connect to TV touchpad") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Open Smart Remote on the selected TV ($hostInput). Enable the TV receiver, then scan its QR or enter its PIN.")
                    OutlinedButton(onClick = {
                        val options = GmsBarcodeScannerOptions.Builder()
                            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                            .enableAutoZoom()
                            .build()
                        GmsBarcodeScanning.getClient(context, options).startScan()
                            .addOnSuccessListener { barcode ->
                                val uri = barcode.rawValue?.let(Uri::parse)?.takeIf { it.isHierarchical }
                                val host = uri?.getQueryParameter("host")
                                val pin = uri?.getQueryParameter("pin")
                                val port = uri?.getQueryParameter("port")?.toIntOrNull()
                                if (uri?.scheme == "smartremote" && uri.host == "touchpad" &&
                                    host == hostInput && port == com.example.smartremote.touchpad.TvTouchpadService.PORT &&
                                    pin?.length == 6 && pin.all(Char::isDigit)) {
                                    pinInput = pin
                                    error = null
                                } else error = "Scan the code on the selected TV."
                            }
                            .addOnFailureListener { error = it.message ?: "QR scan failed. Enter details manually." }
                    }, Modifier.fillMaxWidth()) { Text("Scan TV QR code") }
                    OutlinedTextField(pinInput, { pinInput = it.filter(Char::isDigit).take(6) }, label = { Text("6-digit TV PIN") }, singleLine = true)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(enabled = !connecting && hostInput.isNotBlank() && pinInput.length == 6, onClick = {
                    connecting = true
                    val pin = pinInput
                    pairingScope.launch {
                        val client = TouchpadClient()
                        try {
                            withContext(Dispatchers.IO) { client.connect(hostInput, pin) }
                            touchClient = client
                            showTouchpadSetup = false
                        } catch (e: Exception) {
                            client.close()
                            error = e.message ?: "Could not connect to TV"
                        } finally {
                            connecting = false
                        }
                    }
                }) { Text(if (connecting) "Connecting…" else "Connect") }
            },
            dismissButton = { TextButton({ showTouchpadSetup = false }) { Text("Cancel") } }
        )
    }

    if (showKeyboard && !state.prompt && !showDevices && !showTouchpadSetup) {
        var text by remember(host) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showKeyboard = false },
            title = { Text("Type on TV") },
            text = {
                Column {
                    Row {
                        TextButton({ viewModel.send(RemoteCommand.DELETE) }) { Text("TV backspace") }
                        TextButton({ viewModel.send(RemoteCommand.ENTER) }) { Text("TV enter") }
                    }
                    OutlinedTextField(text, { text = it }, label = { Text("TV text field must be focused") },
                    singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (text.isNotEmpty()) viewModel.sendText(text) { showKeyboard = false }
                    }))
                }
            },
            confirmButton = { Button({ viewModel.sendText(text) { showKeyboard = false } }, enabled = text.isNotEmpty()) { Text("Send") } },
            dismissButton = { TextButton({ showKeyboard = false }) { Text("Cancel") } }
        )
    }
    if (showApps && !state.prompt && !showDevices && !showTouchpadSetup) {
        AlertDialog(
            onDismissRequest = { showApps = false },
            title = { Text("TV apps") },
            text = { Text("Open Smart Remote on TV to browse installed apps with the directional pad, or use a shortcut.") },
            confirmButton = {
                Column {
                    Button({ viewModel.launchApp("smartremote://apps"); showApps = false }) {
                        Text("Browse apps on TV")
                    }
                    listOf("YouTube" to "https://www.youtube.com/", "Netflix" to "https://www.netflix.com/",
                        "Prime Video" to "https://app.primevideo.com/").forEach { (name, link) ->
                        TextButton(onClick = { viewModel.launchApp(link); showApps = false }) { Text(name) }
                    }
                }
            },
            dismissButton = { TextButton({ showApps = false }) { Text("Cancel") } }
        )
    }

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
            text = { Text("This toggles TV power. Waking the TV may require its physical remote.") },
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
    val savedDevices by viewModel.saved.collectAsState()
    var forget by remember { mutableStateOf<com.example.smartremote.model.TvDevice?>(null) }
    forget?.let { device ->
        AlertDialog(onDismissRequest = { forget = null }, title = { Text("Forget ${device.name}?") },
            text = { Text("This removes pairing from this phone. A new TV code will be required.") },
            confirmButton = { TextButton({ viewModel.forget(device); forget = null }) { Text("Forget") } },
            dismissButton = { TextButton({ forget = null }) { Text("Cancel") } })
    }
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
                if (savedDevices.isNotEmpty()) Text("Saved TVs", fontWeight = FontWeight.SemiBold)
                savedDevices.forEach { saved ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable {
                            dismiss()
                            viewModel.select(saved, reset)
                        }.padding(vertical = 10.dp)) {
                            Text(saved.name, color = Accent)
                            Text(saved.host, color = Muted)
                        }
                        TextButton({ forget = saved }) { Text("Forget") }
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
