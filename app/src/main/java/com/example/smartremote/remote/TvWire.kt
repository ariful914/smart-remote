package com.example.smartremote.remote

import java.io.*

// Android TV v2 uses length-delimited protobuf messages.
internal fun variable(n: Int): ByteArray =
    if (n in 0..127) byteArrayOf(n.toByte())
    else byteArrayOf((n or 128).toByte()) + variable(n ushr 7)

internal fun number(id: Int, value: Int) = variable(id * 8) + variable(value)
internal fun field(id: Int, bytes: ByteArray) =
    variable(id * 8 + 2) + variable(bytes.size) + bytes
internal fun field(id: Int, value: String) = field(id, value.toByteArray())

private fun InputStream.variable(): Int {
    var value = 0
    for (shift in 0..28 step 7) {
        val b = read()
        if (b < 0) throw EOFException("TV disconnected")
        value = value or ((b and 127) shl shift)
        if (b < 128) return value
    }
    error("Invalid TV message")
}

internal fun InputStream.frame(): ByteArray {
    val size = variable()
    require(size in 0..1048576)
    return ByteArray(size).also { DataInputStream(this).readFully(it) }
}

internal fun ByteArray.fields(): Map<Int, Any> {
    val input = inputStream()
    return buildMap {
        while (input.available() > 0) {
            val tag = input.variable()
            when (tag and 7) {
                0 -> put(tag ushr 3, input.variable())
                2 -> put(tag ushr 3, input.frame())
                1 -> DataInputStream(input).skipBytes(8)
                5 -> DataInputStream(input).skipBytes(4)
                else -> error("Unsupported TV message")
            }
        }
    }
}
