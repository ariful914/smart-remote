package com.example.smartremote.ui

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.cast.MediaRouteButton
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.smartremote.PlaybackService
import com.example.smartremote.remote.RemoteCommand as Key
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.ConnectionResult

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun MediaScreen(ready: Boolean, send: (Key) -> Unit, close: () -> Unit) {
    BackHandler(onBack = close)
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var device by remember { mutableStateOf<DeviceInfo?>(null) }
    val castAvailable = remember {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var closed = false
        val listener = object : Player.Listener {
            override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) { device = deviceInfo }
            override fun onPlayerError(e: PlaybackException) {
                error = "Playback failed. Check the media link and format."
            }
        }
        future.addListener({
            if (!closed) {
                try {
                    val player = future.get()
                    controller = player
                    device = player.deviceInfo
                    player.addListener(listener)
                } catch (_: Exception) {
                    error = "Media player unavailable. Close Media and try again."
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            closed = true
            controller?.removeListener(listener)
            MediaController.releaseFuture(future)
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().imePadding().widthIn(max = 640.dp)
            .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Media & controls", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(close) { Text("Done") }
            }
            Text("Play a media link", style = MaterialTheme.typography.titleMedium)
            var link by rememberSaveable { mutableStateOf("") }
            val uri = Uri.parse(link.trim())
            val valid = uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null
            OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Direct HTTPS audio or video link") },
                isError = link.isNotBlank() && !valid)
            val remote = device?.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    controller?.apply {
                        error = null
                        setMediaItem(MediaItem.fromUri(uri))
                        prepare()
                        play()
                    }
                }, enabled = valid && controller != null) { Text(if (remote) "Cast" else "Play") }
                TextButton({ controller?.apply { stop(); clearMediaItems() } }) { Text("Stop") }
                Spacer(Modifier.weight(1f))
                if (castAvailable) MediaRouteButton()
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(when {
                remote -> "Playing through Google Cast"
                castAvailable -> "Choose a Cast device or play on this phone."
                else -> "Google Cast is unavailable on this phone."
            })
            controller?.let { player ->
                key(device) {
                    androidx.media3.ui.compose.material3.Player(
                        player = player, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                }
            }
            OutlinedButton({
                try {
                    context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
                } catch (_: RuntimeException) {
                    Toast.makeText(context, "Screen casting settings unavailable", Toast.LENGTH_SHORT).show()
                }
            }, Modifier.fillMaxWidth()) { Text("Open Android screen casting") }
            HorizontalDivider()
            Text("TV remote", style = MaterialTheme.typography.titleMedium)
            if (!ready) Text("Connect a TV from the remote to use these keys.")
            val keys = listOf("Previous" to Key.PREVIOUS, "Play/pause" to Key.PLAY_PAUSE,
                "Next" to Key.NEXT, "Rewind" to Key.REWIND, "Stop" to Key.STOP,
                "Forward" to Key.FAST_FORWARD, "Input" to Key.INPUT, "Settings" to Key.SETTINGS,
                "Guide" to Key.GUIDE, "1" to Key.ONE, "2" to Key.TWO, "3" to Key.THREE,
                "4" to Key.FOUR, "5" to Key.FIVE, "6" to Key.SIX, "7" to Key.SEVEN,
                "8" to Key.EIGHT, "9" to Key.NINE, "Menu" to Key.MENU, "0" to Key.ZERO, "OK" to Key.OK)
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { (label, command) ->
                        FilledTonalButton({ send(command) }, Modifier.weight(1f).heightIn(min = 48.dp),
                            enabled = ready, contentPadding = PaddingValues(4.dp)) { Text(label) }
                    }
                }
            }
        }
    }
}
