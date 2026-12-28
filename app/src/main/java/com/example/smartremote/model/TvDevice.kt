package com.example.smartremote.model

data class TvDevice(
    val name: String,
    val host: String,
    val port: Int?,
    val network: android.net.Network? = null
) {
    val endpoint: String get() = "$host:${port ?: "?"}"
}
