package com.example.smartremote.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.smartremote.remote.RemoteCommand
import com.example.smartremote.ui.theme.SmartRemoteTheme

private val Ice = Color(0xFF79F2DC)
private val Ink = Color(0xFF080D12)
private val Frost = Color(0xFFF0F6FF)
private val Slate = Color(0xFFACBBC9)
private val Hairline = Color.White.copy(alpha = .1f)

@Composable
internal fun RemotePanel(
    state: RemoteUiState,
    find: () -> Unit,
    retry: () -> Unit,
    power: () -> Unit,
    voice: () -> Unit,
    media: () -> Unit,
    protection: () -> Unit,
    keyboard: () -> Unit,
    apps: () -> Unit,
    touchpad: () -> Unit,
    send: (RemoteCommand) -> Unit
) {
    val view = LocalView.current
    fun press(action: () -> Unit) {
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        if (state.ready) action() else find()
    }
    val key: (RemoteCommand) -> Unit = { press { send(it) } }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            Color(0xFF10202A), Ink, Color(0xFF0B1017)
        ))).safeDrawingPadding(),
        contentAlignment = Alignment.Center
    ) {
        val wide = this.maxWidth >= 620.dp && maxWidth > maxHeight
        val margin = if (maxWidth < 360.dp) 16.dp else 22.dp
        val width = minOf(maxWidth - margin * 2, if (wide) 880.dp else 432.dp)
        val height = minOf(maxHeight, 900.dp)
        val compact = height < 710.dp
        val gap = when {
            height < 570.dp -> 5.dp
            compact -> 12.dp
            else -> 20.dp
        }
        val diameter = if (wide) minOf(width * .46f, height - 36.dp, 340.dp)
            else minOf(width - 8.dp, height - (if (compact) 374.dp else 448.dp), 334.dp)
        val dial = diameter.coerceAtLeast(208.dp)
        Column(
            Modifier.width(width).verticalScroll(rememberScrollState()).heightIn(min = height)
                .padding(vertical = gap),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            if (wide) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    DirectionPad(dial, key)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                        Header(protection) { press(power) }
                        DeviceCard(state, find, retry, compact)
                        Column { Shortcuts(compact, { press(voice) }, { press(keyboard) }, { press(apps) }, { press(touchpad) }, media, key) }
                    }
                }
            } else {
                Header(protection) { press(power) }
                Spacer(Modifier.height(gap))
                DeviceCard(state, find, retry, compact)
                Spacer(Modifier.height(gap))
                DirectionPad(dial, key)
                Spacer(Modifier.height(gap))
                Shortcuts(compact, { press(voice) }, { press(keyboard) }, { press(apps) }, { press(touchpad) }, media, key)
            }
        }
    }
}

@Composable
private fun Header(protection: () -> Unit, power: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Sensors, null, tint = Ice, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(10.dp))
        Text("Smart Remote", Modifier.weight(1f), color = Frost, fontSize = 23.sp,
            letterSpacing = (-.8).sp, fontWeight = FontWeight.Bold)
        IconButton(protection) {
            Icon(Icons.Rounded.Shield, "Ad, tracker and spam protection", tint = Ice)
        }
        Box(Modifier.size(50.dp).clip(CircleShape).background(Color(0xFF39262E))
            .border(1.dp, Color(0xFF663840), CircleShape).clickable(role = Role.Button, onClick = power),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PowerSettingsNew, "Power off", Modifier.size(26.dp), Color(0xFFFF8589))
        }
    }
}

@Composable
private fun DeviceCard(state: RemoteUiState, find: () -> Unit, retry: () -> Unit, compact: Boolean) {
    val tv = state.selectedDevice
    val shape = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(
        listOf(Color(0xFF19383E), Color(0xFF142B38), Color(0xFF1A304A))))
        .border(1.dp, Color(0x3365E8DA), shape)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = find)
            .padding(horizontal = 18.dp, vertical = if (compact) 12.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val color = if (state.ready) Ice else if (tv != null) Color(0xFFFFCB8C) else Slate
                    Box(Modifier.size(8.dp).background(color, CircleShape))
                    Spacer(Modifier.width(7.dp))
                    Text(when {
                        state.ready -> "Connected"
                        state.retrying -> "Reconnecting"
                        tv != null -> "Connecting"
                        else -> "Not connected"
                    }, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                if (tv == null) {
                    Row(Modifier.background(Ice, CircleShape).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("Find TV", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.ArrowForward, null, Modifier.size(19.dp), Ink)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tv.name, Modifier.weight(1f, fill = false), color = Frost, fontSize = 21.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Rounded.ExpandMore, "Change TV", tint = Ice)
                    }
                }
            }
            TvIllustration(Modifier.widthIn(max = if (compact) 104.dp else 118.dp).aspectRatio(1.58f))
        }
        if (state.retrying || (tv == null && state.status != RemoteUiState().status)) {
            Text(state.status, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
                color = Frost, fontSize = 14.sp)
        }
        if (state.retrying) {
            TextButton(retry, Modifier.fillMaxWidth()) { Text("Retry now") }
        }
    }
}

// Draw the landscape at the size of the card, with a separate bezel and feet.
@Composable
private fun TvIllustration(modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Box(modifier.drawBehind {
        fun foot(start: Float, end: Float) {
            drawLine(Slate, Offset(size.width * start, size.height * .84f),
                Offset(size.width * end, size.height * .98f), 2.dp.toPx(), StrokeCap.Round)
        }
        foot(.18f, .12f)
        foot(.82f, .88f)
    }) {
        Spacer(Modifier.fillMaxWidth().fillMaxHeight(.88f).border(1.dp, Slate, shape)
            .background(Ink, shape).padding(3.dp).clip(RoundedCornerShape(3.dp))
            .drawWithCache {
                val w = size.width
                val h = size.height
                val sky = Brush.verticalGradient(listOf(Color(0xFF193C86), Color(0xFF2BA9BF), Ice))
                fun ridge(vararg heights: Float) = Path().apply {
                    moveTo(0f, h)
                    heights.forEachIndexed { index, y -> lineTo(w * index / heights.lastIndex, y * h) }
                    lineTo(w, h)
                    close()
                }
                val far = ridge(.6f, .38f, .58f, .44f, .65f, .52f, .6f, .33f)
                val middle = ridge(.44f, .63f, .5f, .66f, .76f, .62f, .43f)
                val near = ridge(.65f, .72f, .85f, .91f, .78f, .71f, .55f)
                onDrawBehind {
                    drawRect(sky)
                    drawCircle(Color(0xFFDDFFF6), h * .13f, Offset(w * .67f, h * .38f))
                    drawPath(far, Color(0xFF378EAC))
                    drawPath(middle, Color(0xFF19567A))
                    drawPath(near, Color(0xFF102944))
                }
            })
    }
}

private fun Modifier.dialFace() = drawWithCache {
    val radius = size.minDimension / 2
    val shade = Brush.radialGradient(listOf(Ink, Color.Transparent), radius = radius * .86f)
    val outline = Stroke(1.dp.toPx())
    onDrawBehind {
        drawCircle(shade)
        repeat(4) { quarter ->
            rotate(quarter * 90f) {
                rotate(45f) {
                    drawLine(Ink.copy(alpha = .62f), center, Offset(center.x, 0f), 1.4.dp.toPx())
                }
                drawLine(Ice.copy(alpha = .75f), Offset(center.x - 6.dp.toPx(), 7.dp.toPx()),
                    Offset(center.x + 6.dp.toPx(), 7.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        drawCircle(Ink, radius * .49f)
        drawCircle(Hairline, radius * .49f, style = outline)
    }
}

@Composable
private fun DirectionPad(diameter: Dp, send: (RemoteCommand) -> Unit) {
    val steel = Brush.verticalGradient(listOf(Color(0xFF3A4B59), Color(0xFF19232F)))
    Box(Modifier.size(diameter).aspectRatio(1f)
        .background(Brush.verticalGradient(listOf(Color(0xFF566574), Color(0xFF1D2A33))), CircleShape)
        .padding(1.dp).background(Color(0xFF05090F), CircleShape)
        .padding(6.dp).background(steel, CircleShape).border(1.dp, Hairline, CircleShape).dialFace(),
        contentAlignment = Alignment.Center) {
        @Composable
        fun direction(align: Alignment, angle: Float, label: String, command: RemoteCommand) {
            val vertical = command == RemoteCommand.UP || command == RemoteCommand.DOWN
            Box(Modifier.align(align)
                .fillMaxWidth(if (vertical) .52f else .27f)
                .fillMaxHeight(if (vertical) .27f else .52f)
                .clip(CircleShape).press { send(command) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowUp, label,
                    Modifier.size(diameter * .145f).graphicsLayer { rotationZ = angle }, tint = Frost)
            }
        }
        direction(Alignment.TopCenter, 0f, "Up", RemoteCommand.UP)
        direction(Alignment.BottomCenter, 180f, "Down", RemoteCommand.DOWN)
        direction(Alignment.CenterStart, -90f, "Left", RemoteCommand.LEFT)
        direction(Alignment.CenterEnd, 90f, "Right", RemoteCommand.RIGHT)
        Box(Modifier.fillMaxWidth(.425f).aspectRatio(1f).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFFB3FFF0), Ice, Color(0xFF3BCEBE))))
            .border(1.dp, Color.White.copy(alpha = .5f), CircleShape)
            .press { send(RemoteCommand.OK) }, contentAlignment = Alignment.Center) {
            Text("OK", fontSize = 24.sp, color = Ink, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Modifier.press(action: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (down) .91f else 1f, label = "Key press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(source, LocalIndication.current, role = Role.Button, onClick = action)
}

@Composable
private fun Shortcuts(compact: Boolean, voice: () -> Unit, keyboard: () -> Unit, apps: () -> Unit, touchpad: () -> Unit, media: () -> Unit, send: (RemoteCommand) -> Unit) {
    val shape = RoundedCornerShape(21.dp)
    val surface = Brush.verticalGradient(listOf(Color(0xFF23303D), Color(0xFF19222D)))
    val size = if (compact) 54.dp else 60.dp
    val spacing = Arrangement.spacedBy(8.dp)
    fun Modifier.tile() = clip(shape).background(surface).border(1.dp, Hairline, shape)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
        @Composable
        fun shortcut(icon: ImageVector, label: String, color: Color = Frost, action: () -> Unit) {
            Column(Modifier.weight(1f).tile().press(action).padding(vertical = if (compact) 9.dp else 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, Modifier.size(26.dp), tint = color)
                Spacer(Modifier.height(4.dp))
                Text(label, fontSize = 14.sp, color = color, fontWeight = FontWeight.Medium)
            }
        }
        shortcut(Icons.Rounded.ArrowBack, "Back") { send(RemoteCommand.BACK) }
        shortcut(Icons.Rounded.Home, "Home") { send(RemoteCommand.HOME) }
        shortcut(Icons.Rounded.Mic, "Voice", Ice, voice)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
        @Composable
        fun action(icon: ImageVector, label: String, callback: () -> Unit) {
            Column(Modifier.weight(1f).tile().press(callback)
                .padding(vertical = if (compact) 9.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, Modifier.size(24.dp), tint = Ice)
                Spacer(Modifier.height(3.dp))
                Text(label, fontSize = 13.sp, color = Frost, fontWeight = FontWeight.Medium)
            }
        }
        action(Icons.Rounded.Keyboard, "Keyboard", keyboard)
        action(Icons.Rounded.Apps, "Apps", apps)
        action(Icons.Rounded.Mouse, "Air mouse", touchpad)
        action(Icons.Rounded.Cast, "Media", media)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
        @Composable
        fun button(icon: ImageVector, label: String, command: RemoteCommand, modifier: Modifier) {
            Box(modifier.press { send(command) }, contentAlignment = Alignment.Center) {
                Icon(icon, label, Modifier.size(27.dp), tint = Frost)
            }
        }
        Row(Modifier.weight(1f).height(size).tile(), verticalAlignment = Alignment.CenterVertically) {
            val key = Modifier.weight(1f).fillMaxHeight()
            button(Icons.Rounded.Remove, "Volume down", RemoteCommand.VOLUME_DOWN, key)
            Icon(Icons.Rounded.VolumeUp, "Volume", Modifier.size(22.dp), tint = Slate)
            button(Icons.Rounded.Add, "Volume up", RemoteCommand.VOLUME_UP, key)
        }
        button(Icons.Rounded.VolumeOff, "Mute", RemoteCommand.MUTE, Modifier.size(size).tile())
        Row(Modifier.size(size).tile().press { send(RemoteCommand.PLAY_PAUSE) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.PlayArrow, "Play or pause", Modifier.size(21.dp), tint = Frost)
            Icon(Icons.Rounded.Pause, null, Modifier.size(18.dp), tint = Frost)
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
        @Composable
        fun channel(label: String, icon: ImageVector, command: RemoteCommand) {
            Row(Modifier.weight(1f).height(42.dp).tile().press { send(command) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(icon, label, tint = Frost)
                Spacer(Modifier.width(4.dp))
                Text(label, color = Frost, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
        channel("Channel up", Icons.Rounded.KeyboardArrowUp, RemoteCommand.CHANNEL_UP)
        channel("Channel down", Icons.Rounded.KeyboardArrowDown, RemoteCommand.CHANNEL_DOWN)
    }
}

@Preview(name = "Phone", widthDp = 390, heightDp = 800)
@Preview(name = "Small phone", widthDp = 320, heightDp = 568)
@Preview(name = "Landscape", widthDp = 800, heightDp = 390)
@Preview(name = "Tablet", widthDp = 1024, heightDp = 768)
@Composable
private fun RemotePreview() {
    SmartRemoteTheme {
        RemotePanel(RemoteUiState(), {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }
}
