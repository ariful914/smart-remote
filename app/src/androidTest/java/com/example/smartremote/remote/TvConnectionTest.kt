package com.example.smartremote.remote

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import java.net.InetAddress
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import javax.net.ssl.*
import kotlinx.coroutines.*
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.*
import org.junit.Test

class TvConnectionTest {
    private val host = "127.0.0.1"
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val context = object : ContextWrapper(app) {
        override fun getSharedPreferences(name: String, mode: Int) =
            app.getSharedPreferences("test-$name", mode)
    }

    // Accept the first client certificate only on the loopback pairing listener.
    private fun server(tv: HeldCertificate, port: Int): SSLServerSocket {
        val keys = HandshakeCertificates.Builder().heldCertificate(tv).build()
        val trust = object : X509TrustManager {
            override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
            override fun checkClientTrusted(chain: Array<X509Certificate>, auth: String) {
                chain.first().checkValidity()
            }
            override fun checkServerTrusted(chain: Array<X509Certificate>, auth: String) =
                error("Server only")
        }
        val tls = SSLContext.getInstance("TLS")
        tls.init(arrayOf(keys.keyManager), arrayOf(trust), null)
        return (tls.serverSocketFactory.createServerSocket(port, 1, InetAddress.getByName(host))
            as SSLServerSocket).apply {
            needClientAuth = true
            soTimeout = 10000
        }
    }

    private fun SSLSocket.emit(bytes: ByteArray) {
        outputStream.write(variable(bytes.size) + bytes)
        outputStream.flush()
    }

    private fun SSLSocket.receive() = inputStream.frame().fields()

    @Test fun pairSendAndRestore() = runBlocking {
        val tv = HeldCertificate.Builder().rsa2048().build()
        val code = CompletableDeferred<String>()
        var client = byteArrayOf()
        val prefs = context.getSharedPreferences("tvKeysV2", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        server(tv, 6467).use { pairing ->
            server(tv, 0).use { control ->
                repeat(2) { attempt ->
                    val remote = AndroidTvRemoteTransport(context)
                    val job = launch(Dispatchers.IO) {
                        remote.connect(host, control.localPort, false, attempt == 1, {
                            check(attempt == 0)
                            remote.submit(runBlocking { code.await() })
                        }, {
                            remote.send(RemoteCommand.OK)
                            remote.send(RemoteCommand.POWER_OFF)
                            remote.close()
                        })
                    }
                    try {
                        if (attempt == 0) (pairing.accept() as SSLSocket).use { socket ->
                            socket.soTimeout = 8000
                            socket.startHandshake()
                            val phone = socket.session.peerCertificates.first().publicKey
                            client = phone.encoded
                            val digest = MessageDigest.getInstance("SHA-256")
                            for (key in listOf(phone, tv.keyPair.public)) {
                                val rsa = key as RSAPublicKey
                                digest.update(rsa.modulus.toByteArray().takeLast(256).toByteArray())
                                digest.update(byteArrayOf(1, 0, 1))
                            }
                            val secret = digest.digest(byteArrayOf(0x12, 0x34))
                            code.complete("%02X1234".format(secret[0]))
                            for ((request, ack) in listOf(10 to 11, 20 to 20, 30 to 31, 40 to 41)) {
                                val msg = socket.receive()
                                assertEquals(200, msg[2])
                                val body = msg[request] as ByteArray
                                if (request == 40) assertArrayEquals(secret, body.fields()[1] as ByteArray)
                                socket.emit(number(1, 2) + number(2, 200) + field(ack, byteArrayOf()))
                            }
                        }
                        (control.accept() as SSLSocket).use { socket ->
                            socket.soTimeout = 8000
                            socket.startHandshake()
                            assertArrayEquals(client, socket.session.peerCertificates.first().publicKey.encoded)
                            socket.emit(field(1, number(1, 99)))
                            assertTrue(1 in socket.receive())
                            socket.emit(field(2, number(1, 99)))
                            assertTrue(2 in socket.receive())
                            val key = (socket.receive()[10] as ByteArray).fields()
                            assertEquals(23, key[1])
                            assertEquals(3, key[2])
                            val power = (socket.receive()[10] as ByteArray).fields()
                            assertEquals(android.view.KeyEvent.KEYCODE_SLEEP, power[1])
                            assertEquals(3, power[2])
                        }
                        job.join()
                    } finally {
                        remote.close()
                        job.cancel()
                    }
                }
            }
        }
        Unit
    }

    @Test fun boundNetworkReportsClosedPort() = runBlocking {
        val manager = app.getSystemService(android.net.ConnectivityManager::class.java)
        val network = manager.activeNetwork
        org.junit.Assume.assumeNotNull(network)
        val prefs = context.getSharedPreferences("tvKeysV2", Context.MODE_PRIVATE)
        prefs.edit().putString(host, "test-tv").putBoolean("v3:$host", true).commit()
        val port = java.net.ServerSocket(0, 1, InetAddress.getByName(host)).use { it.localPort }
        val remote = AndroidTvRemoteTransport(context, network)
        try {
            remote.connect(host, port, false, true, { fail() }, { fail() })
            fail("Unexpected connection")
        } catch (e: java.net.ConnectException) {
            assertTrue(e.message.orEmpty().contains("refused", ignoreCase = true))
        } finally {
            remote.close()
        }
        Unit
    }

    @Test fun rejectsDifferentTv() = runBlocking {
        val prefs = context.getSharedPreferences("tvKeysV2", Context.MODE_PRIVATE)
        prefs.edit().putString(host, "another-tv").putBoolean("v3:$host", true).commit()
        server(HeldCertificate.Builder().rsa2048().build(), 0).use { listener ->
            val peer = launch(Dispatchers.IO) {
                (listener.accept() as SSLSocket).use {
                    it.soTimeout = 8000
                    try { it.startHandshake() } catch (_: java.io.IOException) { }
                }
            }
            val remote = AndroidTvRemoteTransport(context)
            try {
                remote.connect(host, listener.localPort, false, true, { fail() }, { fail() })
                fail("Accepted a different TV")
            } catch (e: SSLException) {
                assertTrue(generateSequence<Throwable>(e) { it.cause }.any {
                    it.message?.contains("TV key changed") == true
                })
            } finally {
                remote.close()
                peer.join()
            }
        }
        Unit
    }
}
