package com.example.smartremote.touchpad

import java.net.InetSocketAddress
import java.net.Socket

class TouchpadClient : AutoCloseable {
    private val socket = Socket()

    fun connect(host: String, pin: String) {
        require(pin.length == 6 && pin.all(Char::isDigit)) { "Enter the 6-digit TV PIN" }
        socket.connect(InetSocketAddress(host, TvTouchpadService.PORT), 5_000)
        socket.soTimeout = 5_000
        val writer = socket.getOutputStream().bufferedWriter()
        writer.write("PAIR $pin\n")
        writer.flush()
        val result = socket.getInputStream().bufferedReader().readLine()
        check(result == "OK") { "TV rejected the PIN" }
        socket.tcpNoDelay = true
        socket.soTimeout = 0
    }

    @Synchronized fun move(dx: Float, dy: Float) = send("M $dx $dy")
    @Synchronized fun keepAlive() = send("PING")
    @Synchronized fun click() = send("C")
    @Synchronized fun rightClick() = send("R")
    @Synchronized fun scroll(dx: Float, dy: Float) = send("S $dx $dy")

    private fun send(line: String) {
        if (!socket.isConnected || socket.isClosed) throw java.io.IOException("Touchpad disconnected")
        socket.getOutputStream().write((line + "\n").toByteArray(Charsets.UTF_8))
    }

    override fun close() {
        runCatching { socket.close() }
    }
}
