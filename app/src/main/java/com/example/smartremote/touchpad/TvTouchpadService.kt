package com.example.smartremote.touchpad

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.view.View
import android.view.WindowManager
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * TV-side LAN receiver. The user must explicitly enable it in Accessibility settings.
 * The TV displays its local PIN in the receiver screen; clients are limited to one session.
 */
class TvTouchpadService : AccessibilityService() {
    @Volatile private var running = false
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var active: Socket? = null
    @Volatile private var listener: ServerSocket? = null
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var pointerX = 0f
    @Volatile private var pointerY = 0f
    private var cursor: CursorView? = null
    private var windowManager: WindowManager? = null
    private var cursorParams: WindowManager.LayoutParams? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (running || (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_TYPE_MASK !=
                android.content.res.Configuration.UI_MODE_TYPE_TELEVISION &&
                !packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK))) return
        running = true
        pointerX = resources.displayMetrics.widthPixels / 2f
        pointerY = resources.displayMetrics.heightPixels / 2f
        executor.execute { acceptLoop() }
    }

    private fun acceptLoop() {
        val server = runCatching { ServerSocket(PORT) }.getOrNull() ?: return
        listener = server
        server.use {
            while (running) {
                val client = try { server.accept() } catch (_: java.io.IOException) { break }
                active = client
                try {
                    if (running) handle(client)
                } catch (_: java.io.IOException) {
                    // Timeout, reset or truncated input ends only this session.
                } finally {
                    runCatching { client.close() }
                    active = null
                    _connected.value = false
                    main.post { hideCursor() }
                }
            }
        }
    }

    private fun java.io.BufferedReader.command(): String? {
        val line = StringBuilder()
        while (line.length < 96) {
            val c = read()
            if (c < 0) return null
            if (c == 10) return line.toString()
            line.append(c.toChar())
        }
        return null
    }

    private fun handle(client: Socket) {
        client.use { socket ->
            socket.soTimeout = 10_000
            val input = socket.getInputStream().bufferedReader()
            val output = socket.getOutputStream().bufferedWriter()
            val first = input.command() ?: return
            val parts = first.split(' ')
            val expected = pairingPin.value
            if (parts.size != 2 || parts[0] != "PAIR" || parts[1] != expected || !pairingPin.compareAndSet(expected, null)) {
                android.os.SystemClock.sleep(500)
                output.write("DENIED\n")
                output.flush()
                return
            }
            output.write("OK\n")
            output.flush()
            socket.keepAlive = true
            socket.tcpNoDelay = true
            socket.soTimeout = 60_000
            _connected.value = true
            main.post { if (running && active === socket) showCursor() }
            while (running) {
                val line = input.command() ?: break
                val values = line.split(' ')
                when (values.firstOrNull()) {
                    "M" -> if (values.size == 3) move(values[1].toFloatOrNull(), values[2].toFloatOrNull())
                    "C" -> click(false)
                    "R" -> click(true)
                    "S" -> if (values.size == 3) scroll(values[1].toFloatOrNull(), values[2].toFloatOrNull())
                }
            }
        }
    }

    private fun move(dx: Float?, dy: Float?) {
        if (dx == null || dy == null || !dx.isFinite() || !dy.isFinite()) return
        val metrics = resources.displayMetrics
        pointerX = (pointerX + dx).coerceIn(1f, metrics.widthPixels - 1f)
        pointerY = (pointerY + dy).coerceIn(1f, metrics.heightPixels - 1f)
        updateCursorPosition()
    }

    private fun click(right: Boolean) {
        val path = Path().apply { moveTo(pointerX, pointerY); lineTo(pointerX + .1f, pointerY + .1f) }
        dispatch(path, if (right) 700 else 80)
    }

    private fun scroll(dx: Float?, dy: Float?) {
        if (dx == null || dy == null || !dx.isFinite() || !dy.isFinite()) return
        val path = Path().apply {
            moveTo(pointerX, pointerY)
            lineTo((pointerX + dx).coerceIn(1f, resources.displayMetrics.widthPixels - 1f),
                (pointerY + dy).coerceIn(1f, resources.displayMetrics.heightPixels - 1f))
        }
        dispatch(path, 180)
    }

    private fun dispatch(path: Path, duration: Long) {
        if (Build.VERSION.SDK_INT < 24) return
        val stroke = GestureDescription.StrokeDescription(path, 0, duration)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        running = false
        runCatching { listener?.close() }
        runCatching { active?.close() }
        _connected.value = false
        hideCursor()
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun hideCursor() {
        cursor?.let { view -> runCatching { windowManager?.removeView(view) } }
        cursor = null
        cursorParams = null
    }

    private fun showCursor() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm
        val view = CursorView()
        cursor = view
        val params = WindowManager.LayoutParams(48, 48,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.START; x = pointerX.toInt() - 20; y = pointerY.toInt() - 20 }
        cursorParams = params
        runCatching { wm.addView(view, params) }
    }

    private fun updateCursorPosition() {
        main.post {
            cursorParams?.let { params ->
                params.x = (pointerX - 20f).toInt()
                params.y = (pointerY - 20f).toInt()
                runCatching { windowManager?.updateViewLayout(cursor, params) }
            }
            cursor?.invalidate()
        }
    }

    private inner class CursorView : View(this@TvTouchpadService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF79F2DC.toInt(); style = Paint.Style.FILL }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            paint.color = 0xFF79F2DC.toInt()
            canvas.drawCircle(20f, 20f, 12f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = android.graphics.Color.WHITE
            canvas.drawCircle(20f, 20f, 15f, paint)
            paint.style = Paint.Style.FILL
        }
    }

    companion object {
        private val _connected = MutableStateFlow(false)
        val connected = _connected.asStateFlow()
        const val PORT = 47632
        internal val pairingPin = MutableStateFlow<String?>(null)
    }
}
