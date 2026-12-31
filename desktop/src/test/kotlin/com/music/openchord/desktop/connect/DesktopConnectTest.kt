package com.music.openchord.desktop.connect

import com.music.bitchord.connect.ConnectCrypto
import com.music.bitchord.connect.ConnectMessage
import com.music.bitchord.connect.ConnectProtocol
import com.music.bitchord.connect.Control
import com.music.bitchord.connect.Hello
import com.music.bitchord.connect.Load
import com.music.bitchord.connect.PairOffer
import com.music.bitchord.connect.PairedDevice
import com.music.bitchord.connect.Ready
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.RepeatModes
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import java.nio.file.Files
import java.security.interfaces.ECPublicKey
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopConnectTest {

    @Test
    fun storePersistsIdentityRenamePairAndForget() {
        val dir = Files.createTempDirectory("oc-connect-store-test")
        try {
            val file = dir.resolve("connect_paired.json")
            val store = DesktopConnectStore(file)
            val originalId = store.deviceId
            assertTrue(originalId.isNotBlank())
            assertTrue(store.name.isNotBlank())

            assertEquals("Studio PC", store.renamePc("  Studio PC  "))
            val keyBytes = ByteArray(32) { it.toByte() }
            val keyB64 = Base64.getEncoder().encodeToString(keyBytes)
            store.remember(
                PairedDevice(
                    id = "phone-1",
                    name = "Old Name",
                    platform = "android",
                    form = "phone",
                    key = keyB64,
                    pairedAt = 1234L,
                ),
            )
            store.updateEndpoint("phone-1", "192.168.1.42", 47231)
            store.renamePeer("phone-1", "Pixel 9")

            val reloaded = DesktopConnectStore(file)
            assertEquals(originalId, reloaded.deviceId)
            assertEquals("Studio PC", reloaded.name)
            val peer = reloaded.find("phone-1")
            assertNotNull(peer)
            assertEquals("Pixel 9", peer?.name)
            assertEquals("192.168.1.42", peer?.lastHost)
            assertEquals(47231, peer?.lastPort)
            assertTrue(keyBytes.contentEquals(reloaded.keyOf("phone-1")))

            reloaded.forget("phone-1")
            assertNull(reloaded.find("phone-1"))
            assertTrue(DesktopConnectStore(file).paired().isEmpty())
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun loopbackPairingEncryptedControlAndHandOff() = runBlocking {
        val dir = Files.createTempDirectory("oc-connect-loopback-test")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val serverCode = CompletableDeferred<String>()
        val clientCode = CompletableDeferred<String>()
        val receivedLoad = CompletableDeferred<Load>()
        val serverReady = CompletableDeferred<Unit>()
        val controlAck = CompletableDeferred<Unit>()
        val pauseInvoked = AtomicBoolean(false)
        val playing = AtomicBoolean(true)
        val testSong = Song(
            videoId = "dQw4w9WgXcQ",
            title = "Loopback Track",
            artist = "Test Artist",
            thumbnailUrl = null,
            durationText = "3:33",
            fromAutoplay = false,
        )

        val server = embeddedServer(CIO, host = "127.0.0.1", port = 0) {
            install(WebSockets)
            routing {
                webSocket(ConnectProtocol.PATH) {
                    val helloText = (incoming.receive() as Frame.Text).readText()
                    val clientHello = ConnectProtocol.json.decodeFromString(ConnectMessage.serializer(), helloText) as Hello
                    val serverNonce = ConnectCrypto.nonce()
                    val reply = Hello(
                        id = "phone-loopback-1",
                        name = "Test Phone",
                        platform = "android",
                        form = "phone",
                        app = "1.11.1",
                        nonce = Base64.getEncoder().encodeToString(serverNonce),
                        known = false,
                    )
                    send(Frame.Text(ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), reply)))

                    val offerText = (incoming.receive() as Frame.Text).readText()
                    val clientOffer = ConnectProtocol.json.decodeFromString(ConnectMessage.serializer(), offerText) as PairOffer
                    val own = ConnectCrypto.generateKeyPair()
                    val ownPub = ConnectCrypto.encodePublic(own.public as ECPublicKey)
                    send(
                        Frame.Text(
                            ConnectProtocol.json.encodeToString(
                                ConnectMessage.serializer(),
                                PairOffer(Base64.getEncoder().encodeToString(ownPub)),
                            ),
                        ),
                    )

                    val clientNonce = Base64.getDecoder().decode(clientHello.nonce)
                    val clientPub = Base64.getDecoder().decode(clientOffer.pub)
                    val peerPubKey = ConnectCrypto.decodePublic(clientPub, own.public as ECPublicKey)
                    val shared = ConnectCrypto.agree(own, peerPubKey)
                    val transcript = ConnectCrypto.transcript(clientHello.id, reply.id, clientNonce, serverNonce, clientPub, ownPub)
                    serverCode.complete(ConnectCrypto.pairingCode(shared, transcript))

                    val pairKey = ConnectCrypto.pairingKey(shared, transcript)
                    val (c2s, s2c) = ConnectCrypto.sessionKeys(pairKey, clientNonce, serverNonce)
                    val channel = ConnectCrypto.Channel(sendKey = s2c, receiveKey = c2s)

                    // Wait briefly until client has computed its pairing prompt before confirming.
                    kotlinx.coroutines.delay(50)
                    val readyBytes = ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), Ready("Test Phone")).toByteArray()
                    send(Frame.Binary(true, channel.seal(readyBytes)))
                    serverReady.complete(Unit)

                    // Send an encrypted Control("pause") right after Ready.
                    val pauseBytes = ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), Control("pause")).toByteArray()
                    send(Frame.Binary(true, channel.seal(pauseBytes)))
                    controlAck.complete(Unit)

                    for (frame in incoming) {
                        if (frame !is Frame.Binary) continue
                        val plain = channel.open(frame.readBytes()) ?: break
                        val msg = ConnectProtocol.json.decodeFromString(ConnectMessage.serializer(), plain.decodeToString())
                        if (msg is Load) {
                            receivedLoad.complete(msg)
                        }
                    }
                }
            }
        }

        server.start(wait = false)
        val manager = DesktopConnectManager(
            store = DesktopConnectStore(dir.resolve("connect_paired.json")),
            adapter = object : DesktopPlaybackAdapter {
                override fun snapshot() = DesktopPlaybackSnapshot(
                    active = true,
                    playing = playing.get(),
                    buffering = false,
                    ended = false,
                    currentSong = testSong,
                    queue = listOf(testSong),
                    currentIndex = 0,
                    positionMs = 42_000L,
                    durationMs = 213_000L,
                    volume = 0.8f,
                    repeatMode = RepeatModes.OFF,
                    shuffle = false,
                )

                override fun play() { playing.set(true) }
                override fun pause() { playing.set(false); pauseInvoked.set(true) }
                override fun next() = Unit
                override fun previous() = Unit
                override fun seekToMs(ms: Long) = Unit
                override fun setVolume(fraction: Float) = Unit
                override fun setMuted(muted: Boolean) = Unit
                override fun setRepeatMode(mode: Int) = Unit
                override fun setShuffle(enabled: Boolean) = Unit
                override fun setAutoplay(enabled: Boolean) = Unit
                override fun playQueue(songs: List<Song>, startIndex: Int, startPositionMs: Long, autoPlay: Boolean) = Unit
                override fun jumpToIndex(index: Int, id: String?) = Unit
            },
            scope = scope,
            appVersion = "1.11.1",
        )

        try {
            val port = server.engine.resolvedConnectors().first().port
            manager.start(enableDiscovery = false)
            manager.connect("127.0.0.1", port, isAutoReconnect = false)

            withTimeout(5_000) {
                while (!clientCode.isCompleted && !serverReady.isCompleted) {
                    manager.pairingPrompt.value?.code?.let { if (!clientCode.isCompleted) clientCode.complete(it) }
                    kotlinx.coroutines.delay(5)
                }
                serverReady.await()
                controlAck.await()
                val expectedCode = serverCode.await()
                assertEquals(6, expectedCode.length)
                if (clientCode.isCompleted) {
                    assertEquals(expectedCode, clientCode.await())
                }
                while (manager.peers.value.isEmpty() || !pauseInvoked.get()) {
                    kotlinx.coroutines.delay(20)
                }
            }

            assertEquals(1, manager.peers.value.size)
            assertEquals("Test Phone", manager.peers.value.first().name)
            assertEquals(1, manager.paired.value.size)
            assertTrue("Expected Control('pause') to invoke adapter.pause()", pauseInvoked.get())
            assertFalse(playing.get())

            assertTrue(manager.handOffToPhone("phone-loopback-1"))
            val load = withTimeout(5_000) { receivedLoad.await() }
            assertEquals(1, load.tracks.size)
            assertEquals("dQw4w9WgXcQ", load.tracks.first().id)
            assertEquals(42_000L, load.positionMs)

            manager.dismissHandoff("phone-loopback-1:dQw4w9WgXcQ:0")
            assertTrue("phone-loopback-1:dQw4w9WgXcQ:0" in manager.dismissedHandoffs.value)
        } finally {
            manager.stop()
            scope.cancel()
            server.stop(200, 500)
            dir.toFile().deleteRecursively()
        }
    }
}
