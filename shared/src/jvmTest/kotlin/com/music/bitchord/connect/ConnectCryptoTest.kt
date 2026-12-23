package com.music.bitchord.connect

import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.interfaces.ECPublicKey
import java.security.spec.ECPrivateKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies OpenChord Connect's crypto against the BitChord Connect v1 wire
 * vector, replay/tamper rejection, and JSON round-tripping for protocol frames.
 */
class ConnectCryptoTest {

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private val clientPriv = hex("11".repeat(32))
    private val clientPub = hex(
        "040217e617f0b6443928278f96999e69a23a4f2c152bdf6d6cdf66e5b80282d4ed" +
            "194a7debcb97712d2dda3ca85aa8765a56f45fc758599652f2897c65306e5794",
    )
    private val serverPub = hex(
        "04d65a93977caa3d1b081852ff57a79e465f1660577304baead505dd3a48589cf3" +
            "50185e895372df6221ea3a137557e473fddb6755f05bd507c3c533fce9c91285",
    )
    private val clientNonce = hex("000102030405060708090a0b0c0d0e0f")
    private val serverNonce = hex("101112131415161718191a1b1c1d1e1f")

    @Test
    fun matchesTheBitChordConnectVector() {
        val template = ConnectCrypto.generateKeyPair().public as ECPublicKey
        val clientPublic = ConnectCrypto.decodePublic(clientPub, template)
        assertArrayEquals(clientPub, ConnectCrypto.encodePublic(clientPublic))
        val clientPrivate = KeyFactory.getInstance("EC")
            .generatePrivate(ECPrivateKeySpec(BigInteger(1, clientPriv), template.params))
        val shared = ConnectCrypto.agree(KeyPair(clientPublic, clientPrivate), ConnectCrypto.decodePublic(serverPub, template))
        assertArrayEquals(hex("ccfc261f58193c98ca4ad4a53bbac6f0ee29bc4d48438090446908622ca79af6"), shared)

        val transcript = ConnectCrypto.transcript("pc-1", "phone-1", clientNonce, serverNonce, clientPub, serverPub)
        assertArrayEquals(hex("917f3df64a233368e3e6fd15c9a0299a88097a7e5f5c85373af37c212eb2cecd"), transcript)
        assertEquals("015679", ConnectCrypto.pairingCode(shared, transcript))

        val key = ConnectCrypto.pairingKey(shared, transcript)
        assertArrayEquals(hex("4395c41fe2edb50476682d294cc441beb83c3721cb756b86afe3a516db84d6bb"), key)

        val (c2s, s2c) = ConnectCrypto.sessionKeys(key, clientNonce, serverNonce)
        assertArrayEquals(hex("5a1cc364da8fec0cff7e5e1e14bab99412c950ea5b07f52ebad3144feed8c4cd"), c2s)
        assertArrayEquals(hex("5e0773202f352971f0ee9669dadf26d312e69dcb487e563f048af3bf45471565"), s2c)

        val frame = hex("0000000000000001127adc3851297a36a8a24bdb9988b8f379cba30a0503bff86b86cd81b0")
        val phone = ConnectCrypto.Channel(sendKey = s2c, receiveKey = c2s)
        assertEquals("{\"t\":\"ready\"}", phone.open(frame)?.decodeToString())
        assertNull(phone.open(frame))

        val desktop = ConnectCrypto.Channel(sendKey = c2s, receiveKey = s2c)
        assertArrayEquals(frame, desktop.seal("{\"t\":\"ready\"}".toByteArray()))
    }

    @Test
    fun ephemeralPairingMatchesOnBothSides() {
        val pc = ConnectCrypto.generateKeyPair()
        val phone = ConnectCrypto.generateKeyPair()
        val pcPub = ConnectCrypto.encodePublic(pc.public as ECPublicKey)
        val phonePub = ConnectCrypto.encodePublic(phone.public as ECPublicKey)
        val n1 = ConnectCrypto.nonce()
        val n2 = ConnectCrypto.nonce()

        val pcShared = ConnectCrypto.agree(pc, ConnectCrypto.decodePublic(phonePub, pc.public as ECPublicKey))
        val phoneShared = ConnectCrypto.agree(phone, ConnectCrypto.decodePublic(pcPub, phone.public as ECPublicKey))
        val t = ConnectCrypto.transcript("pc-id", "phone-id", n1, n2, pcPub, phonePub)

        assertEquals(ConnectCrypto.pairingCode(pcShared, t), ConnectCrypto.pairingCode(phoneShared, t))
        assertArrayEquals(ConnectCrypto.pairingKey(pcShared, t), ConnectCrypto.pairingKey(phoneShared, t))
    }

    @Test
    fun forgedAndReplayedFramesAreRefused() {
        val key = ByteArray(32) { 7 }
        val (c2s, s2c) = ConnectCrypto.sessionKeys(key, clientNonce, serverNonce)
        val sender = ConnectCrypto.Channel(c2s, s2c)
        val receiver = ConnectCrypto.Channel(s2c, c2s)

        val first = sender.seal("first".toByteArray())
        assertEquals("first", receiver.open(first)?.decodeToString())
        assertNull(receiver.open(first))

        val second = sender.seal("second".toByteArray())
        second[second.size - 1] = (second.last() + 1).toByte()
        assertNull(receiver.open(second))
    }

    @Test
    fun protocolMessagesRoundTrip() {
        val messages: List<ConnectMessage> = listOf(
            Hello(id = "pc1", name = "Work PC", platform = "windows", form = "desktop", app = "1.11.1", nonce = "AAAA"),
            PairOffer(pub = "BBBB"),
            Ready(name = "Md's S24 FE"),
            ConnectError(code = "declined", message = "Denied"),
            State(
                active = true,
                playing = true,
                track = ConnectTrack(id = "dQw4w9WgXcQ", title = "Song", artist = "Artist", durationMs = 213_000L),
                positionMs = 15_000L,
                durationMs = 213_000L,
                volume = 0.8f,
                repeat = ConnectProtocol.RepeatMode.ALL,
                shuffle = true,
            ),
            Queue(tracks = listOf(ConnectTrack(id = "dQw4w9WgXcQ", title = "Song")), index = 0),
            Load(tracks = listOf(ConnectTrack(id = "dQw4w9WgXcQ", title = "Song")), index = 0, positionMs = 4000L, playing = true),
            Control(action = "mute", muted = true),
            Control(action = "volume", volume = 0.5f),
            Release(stop = true),
            DeviceInfo(name = "Living Room PC"),
            AddonsRequest,
            Addons(addons = listOf(ConnectAddon(url = "https://example.com", name = "Open Addon"))),
            Favorite(id = "dQw4w9WgXcQ", liked = true),
        )
        for (msg in messages) {
            val encoded = ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), msg)
            val decoded = ConnectProtocol.json.decodeFromString(ConnectMessage.serializer(), encoded)
            assertEquals(msg, decoded)
        }
    }

    @Test
    fun durationsAndTrackIdsValidate() {
        assertEquals(225_000L, parseConnectDurationMs("3:45"))
        assertEquals(3_723_000L, parseConnectDurationMs("1:02:03"))
        assertEquals("3:45", formatConnectDuration(225_000L))
        assertEquals("1:02:03", formatConnectDuration(3_723_000L))
        assertTrue(isPortableConnectTrackId("dQw4w9WgXcQ"))
    }
}
