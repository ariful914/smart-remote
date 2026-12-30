package com.example.smartremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.smartremote.touchpad.TouchpadClient
import kotlinx.coroutines.Dispatchers
import kotlin.math.abs

@Composable
fun TouchpadScreen(client: TouchpadClient, onClose: () -> Unit, sendBack: () -> Unit, sendHome: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val events = remember(client) { Channel<() -> Unit>(64) }
    LaunchedEffect(client) {
        try {
            withContext(Dispatchers.IO) {
                while (true) {
                    val event = withTimeoutOrNull(15_000) { events.receive() }
                    if (event == null) client.keepAlive() else event()
                }
            }
        } catch (_: java.io.IOException) {
            android.widget.Toast.makeText(context, "Air mouse disconnected", android.widget.Toast.LENGTH_SHORT).show()
            onClose()
        } finally {
            events.cancel()
        }
    }
    Surface(Modifier.fillMaxSize(), color = Color(0xFF081018)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Rounded.ArrowBack, "Back to remote", tint = Color.White) }
                Text("Air mouse", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleLarge)
                Icon(Icons.Rounded.Mouse, null, tint = Color(0xFF79F2DC))
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().weight(1f).background(Color(0xFF16232F), RoundedCornerShape(28.dp))
                    .pointerInput(client) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var previous = down.position
                            val started = down.uptimeMillis
                            var moved = false
                            var fingers = 1
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    if (!moved) {
                                        val duration = event.changes.maxOfOrNull { it.uptimeMillis - started } ?: 0
                                        events.trySend {
                                            if (duration > 550) client.rightClick() else client.click()
                                        }
                                    }
                                    break
                                }
                                if (pressed.size != fingers) {
                                    fingers = pressed.size
                                    moved = true
                                    previous = pressed.map { it.position }.reduce { a, b -> a + b } / fingers.toFloat()
                                    continue
                                }
                                if (pressed.size >= 2) {
                                    val current = pressed.map { it.position }.reduce { a, b -> a + b } / pressed.size.toFloat()
                                    val delta = current - previous
                                    if (abs(delta.x) + abs(delta.y) > 1f) {
                                        moved = true
                                        events.trySend { client.scroll(-delta.x, -delta.y) }
                                    }
                                    previous = current
                                } else {
                                    val change = pressed.first()
                                    val delta = change.position - previous
                                    if (abs(delta.x) + abs(delta.y) > 1f) {
                                        moved = true
                                        events.trySend { client.move(delta.x, delta.y) }
                                    }
                                    previous = change.position
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.TouchApp, null, Modifier.size(42.dp), tint = Color(0xFF79F2DC))
                    Spacer(Modifier.height(12.dp))
                    Text("Move · tap to click · two fingers to scroll", color = Color.White)
                    Text("Hold for a long press", color = Color(0xFFACBBC9))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(sendBack, Modifier.weight(1f)) { Text("Back") }
                OutlinedButton(sendHome, Modifier.weight(1f)) { Text("Home") }
                Button(onClose, Modifier.weight(1f)) { Text("Done") }
            }
        }
    }
}
