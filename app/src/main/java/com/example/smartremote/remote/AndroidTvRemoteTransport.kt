package com.example.smartremote.remote

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.net.Network
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec
import okhttp3.tls.HeldCertificate
import java.net.InetSocketAddress
import java.net.Socket
import java.security.*
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout

class AndroidTvRemoteTransport(context: Context, private val network: Network? = null) : AutoCloseable {
    private val pins = context.getSharedPreferences("tvKeysV2", Context.MODE_PRIVATE)
    private val code = CompletableDeferred<String>()
    private val alias = "SmartRemoteTLSv2"
    @Volatile private var socket: SSLSocket? = null
    @Volatile private var closed = false
    @Volatile private var activeFeatures = 0
    @Volatile private var imeCounter = 0
    @Volatile private var imeFieldCounter = 0

    fun submit(value: String) = code.complete(value)

    // Keep the original non-exportable identity for TVs paired before this change.
    private fun identity(legacy: Boolean): KeyStore.PrivateKeyEntry = synchronized(identityLock) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (legacy) {
            return@synchronized checkNotNull(store.getEntry(alias, null) as? KeyStore.PrivateKeyEntry) {
                "Phone key unavailable. Select Pair again over Wi-Fi."
            }
        }

        // Let the TLS provider sign directly. Keystore protects the identity at rest.
        val keyName = "SmartRemoteIdentityV3"
        val saved = pins.getString(keyName, null)
        val wrappingKey = store.getKey(keyName, null) ?: run {
            check(saved == null) { "Phone key unavailable. Select Pair again over Wi-Fi." }
            KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(keyName,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build())
            }.generateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val identity = if (saved == null) {
            val created = HeldCertificate.Builder().rsa2048().commonName("SmartRemote")
                .duration(3650, java.util.concurrent.TimeUnit.DAYS).build()
            cipher.init(Cipher.ENCRYPT_MODE, wrappingKey)
            val pem = created.certificatePem() + created.privateKeyPkcs8Pem()
            val encrypted = cipher.iv + cipher.doFinal(pem.toByteArray())
            check(pins.edit().putString(keyName, java.util.Base64.getEncoder()
                .encodeToString(encrypted)).commit()) { "Could not save phone key." }
            created
        } else {
            val bytes = java.util.Base64.getDecoder().decode(saved)
            cipher.init(Cipher.DECRYPT_MODE, wrappingKey, GCMParameterSpec(128, bytes, 0, 12))
            HeldCertificate.decode(String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
        }
        KeyStore.PrivateKeyEntry(identity.keyPair.private, arrayOf(identity.certificate))
    }

    private companion object {
        val identityLock = Any()

        private fun frame(bytes: ByteArray) = variable(bytes.size) + bytes

        // Key frames are identical across sessions and never contain pairing data.
        val keyFrames = RemoteCommand.entries.associateWith { command ->
            frame(field(10, number(1, command.androidKey) + number(2, 3)))
        }
    }

    private fun open(host: String, port: Int, entry: KeyStore.PrivateKeyEntry, expected: String?): SSLSocket {
        val client = object : X509ExtendedKeyManager() {
            override fun chooseClientAlias(types: Array<String>, issuers: Array<Principal>?, s: Socket?) = alias
            override fun chooseEngineClientAlias(
                types: Array<String>, issuers: Array<Principal>?, engine: SSLEngine?
            ) = alias
            override fun getClientAliases(type: String, issuers: Array<Principal>?) = arrayOf(alias)
            override fun getCertificateChain(name: String) = arrayOf(entry.certificate as X509Certificate)
            override fun getPrivateKey(name: String) = entry.privateKey
            override fun getServerAliases(type: String, issuers: Array<Principal>?) = null
            override fun chooseServerAlias(type: String, issuers: Array<Principal>?, s: Socket?) = null
        }
        val tv = object : X509TrustManager {
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain: Array<X509Certificate>, auth: String) =
                throw java.security.cert.CertificateException()
            override fun checkServerTrusted(chain: Array<X509Certificate>, auth: String) {
                // First pairing authenticates both RSA keys via the on-screen code.
                if (expected != null && pin(chain.first().publicKey) != expected)
                    throw java.security.cert.CertificateException("TV key changed. Pair again.")
            }
        }
        val tls = SSLContext.getInstance("TLS")
        tls.init(arrayOf(client), arrayOf(tv), null)
        val link = tls.socketFactory.createSocket() as SSLSocket
        socket = link
        if (closed) {
            link.close()
            error("Disconnected")
        }
        try {
            network?.bindSocket(link)
            link.keepAlive = true
            link.tcpNoDelay = true
            link.soTimeout = 15000
            link.connect(InetSocketAddress(host, port), 6000)
            link.startHandshake()
        } catch (e: Exception) {
            runCatching { link.close() }
            throw e
        }
        return link
    }

    private fun pin(key: PublicKey) = java.util.Base64.getEncoder().encodeToString(key.encoded)

    private fun write(bytes: ByteArray) = writeFrame(frame(bytes))

    @Synchronized private fun writeFrame(bytes: ByteArray) {
        val stream = checkNotNull(socket).outputStream
        stream.write(bytes)
        stream.flush()
    }

    private suspend fun pair(host: String, entry: KeyStore.PrivateKeyEntry, prompt: () -> Unit): String {
        open(host, 6467, entry, null).use { link ->
            fun exchange(id: Int, body: ByteArray, ack: Int) {
                write(number(1, 2) + number(2, 200) + field(id, body))
                val response = link.inputStream.frame().fields()
                check(response[2] == 200 && ack in response) { "TV refused pairing. Try again." }
            }
            exchange(10, field(1, "atvremote") + field(2, "SmartRemote"), 11)
            val hex = field(1, number(1, 3) + number(2, 6))
            exchange(20, hex + number(3, 1), 20)
            exchange(30, hex + number(2, 1), 31)
            prompt()
            val value = withTimeout(90000) { code.await() }
            val server = link.session.peerCertificates.first().publicKey
            val hash = MessageDigest.getInstance("SHA-256")
            for (key in listOf(entry.certificate.publicKey, server)) {
                require(key is RSAPublicKey)
                for (part in listOf(key.modulus, key.publicExponent)) {
                    val bytes = part.toByteArray()
                    hash.update(if (bytes.first() == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes)
                }
            }
            val secret = hash.digest(value.chunked(2).drop(1).map { it.toInt(16).toByte() }.toByteArray())
            check(secret.first() == value.take(2).toInt(16).toByte()) { "Incorrect TV code. Pair again." }
            exchange(40, field(1, secret), 41)
            return pin(server)
        }
    }

    suspend fun connect(host: String, port: Int, reset: Boolean, restoring: Boolean, prompt: () -> Unit, ready: () -> Unit) {
        val saved = pins.getString(host, null)
        val versionKey = "v3:$host"
        val entry = identity(!reset && saved != null && !pins.getBoolean(versionKey, false))
        check(!restoring || saved != null) { "Select this TV to pair again" }
        val key = if (reset || saved == null) pair(host, entry, prompt).also {
            pins.edit().putString(host, it).putBoolean(versionKey, true).apply()
        } else saved
        open(host, port, entry, key).use { link ->
            var features = 615 // PING, KEY, IME, POWER, VOLUME and APP_LINK
            while (!closed) {
                val msg = link.inputStream.frame().fields()
                when {
                    1 in msg -> {
                        features = features and ((msg[1] as ByteArray).fields()[1] as? Int ?: 0)
                        activeFeatures = features
                        check(features and 2 != 0) { "TV does not support keys" }
                        val info = number(3, 1) + field(4, "1") + field(5, "SmartRemote") + field(6, "1.0")
                        write(field(1, number(1, features) + field(2, info)))
                    }
                    2 in msg -> {
                        write(field(2, number(1, features)))
                        // A quiet TV can stay idle indefinitely. TCP keepalive and
                        // Wi-Fi loss still signal broken connections.
                        link.soTimeout = 0
                        ready()
                    }
                    8 in msg -> {
                        val nonce = (msg[8] as ByteArray).fields()[1] as? Int ?: 0
                        write(field(9, number(1, nonce)))
                    }
                    20 in msg -> {
                        val inject = (msg[20] as ByteArray).fields()
                        val appInfo = (inject[1] as? ByteArray)?.fields().orEmpty()
                        val textStatus = (inject[2] as? ByteArray)?.fields().orEmpty()
                        imeCounter = appInfo[1] as? Int ?: imeCounter
                        imeFieldCounter = textStatus[1] as? Int ?: imeFieldCounter
                    }
                    21 in msg -> {
                        val edit = (msg[21] as ByteArray).fields()
                        if (imeCounter == 0) imeCounter = edit[1] as? Int ?: 0
                        if (imeFieldCounter == 0) imeFieldCounter = edit[2] as? Int ?: 0
                    }
                    22 in msg -> {
                        val request = (msg[22] as ByteArray).fields()
                        val textStatus = (request[2] as? ByteArray)?.fields().orEmpty()
                        imeFieldCounter = textStatus[1] as? Int ?: imeFieldCounter
                    }
                }
            }
        }
    }

    fun send(command: RemoteCommand) = writeFrame(keyFrames.getValue(command))

    @Synchronized fun sendText(text: String) {
        require(text.isNotEmpty()) { "Enter text to send" }
        check(activeFeatures and 4 != 0) { "This TV does not support remote keyboard input" }
        check(imeCounter != 0 && imeFieldCounter != 0) { "Select a text field on the TV first" }
        val length = text.length
        val textStatus = number(1, length) + field(2, text) + number(3, length) + number(4, length)
        val editInfo = field(1, textStatus) + number(2, 1)
        writeFrame(frame(field(21, number(1, imeCounter) + number(2, imeFieldCounter) + field(3, editInfo))))
    }

    fun launchApp(appLink: String) {
        check(activeFeatures and 512 != 0) { "This TV does not support app links" }
        require(appLink == "smartremote://apps" || appLink.startsWith("https://") || appLink.startsWith("market://"))
        writeFrame(frame(field(90, field(1, appLink))))
    }

    override fun close() {
        closed = true
        code.cancel()
        runCatching { socket?.close() }
    }
}
