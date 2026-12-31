package com.music.openchord.desktop.platform

import com.music.bitchord.data.listentogether.JoinRequest
import com.music.bitchord.data.listentogether.PartyKaraokeSync
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.listentogether.PartyMembership
import com.music.bitchord.data.listentogether.PartyPlayback
import com.music.bitchord.data.listentogether.PartyQueue
import com.music.bitchord.data.listentogether.PartySnapshot
import com.music.bitchord.data.listentogether.PartyTrack
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopListenTogetherLiveJamTest {

    private class FakeTransport : PartyTransport {
        val sentFrames = CopyOnWriteArrayList<String>()
        val incoming = Channel<String>(Channel.UNLIMITED)
        val connected = CompletableDeferred<Unit>()

        override suspend fun createParty(httpBase: String, request: JoinRequest): PartyMembership {
            val host = PartyMember(memberId = "m1", userId = request.userId, displayName = request.displayName, isHost = true, connected = true)
            return PartyMembership(
                code = "JAM123",
                token = "tok123",
                you = host,
                party = PartySnapshot(
                    code = "JAM123",
                    members = listOf(host),
                    playback = PartyPlayback(seq = 1),
                    queue = PartyQueue(
                        seq = 1,
                        index = 0,
                        items = listOf(
                            PartyTrack(videoId = "cur", title = "Current"),
                            PartyTrack(videoId = "up1", title = "Next Track", votes = 2, votedBy = listOf("m1", "m2")),
                        ),
                    ),
                ),
            )
        }

        override suspend fun joinParty(httpBase: String, code: String, request: JoinRequest, rejoinToken: String?): PartyMembership =
            createParty(httpBase, request)

        override suspend fun leaveParty(httpBase: String, code: String, token: String) = Unit

        override suspend fun openWebSocket(wsBase: String, code: String, token: String, onConnected: suspend (PartyWebSocketSession) -> Unit) {
            val session = object : PartyWebSocketSession {
                override suspend fun send(text: String) {
                    sentFrames.add(text)
                }

                override suspend fun receiveOrNull(): String? = incoming.receiveCatching().getOrNull()

                override suspend fun close() {
                    incoming.close()
                }
            }
            connected.complete(Unit)
            onConnected(session)
        }

        override fun close() {
            incoming.close()
        }
    }

    @Test
    fun sendsQueueVoteReactionAndKaraokeAndParsesIncomingFrames() = runBlocking {
        val transport = FakeTransport()
        val client = DesktopListenTogetherClient(transport = transport)
        try {
            val created = client.createRoom("Host")
            assertTrue(created.isSuccess)
            withTimeout(2_000L) { transport.connected.await() }

            // Initial queue vote state hydrated into PartyUi.
            assertEquals(2, client.party.value.queueVotes["up1"])
            assertTrue("up1" in client.party.value.myVotes)

            client.toggleQueueVote("up1")
            client.sendReaction("🔥")
            client.publishKaraokeSync(enabled = true, vocalLevel = 0.25f, lineIndex = 3, positionMs = 15_000L, trackVideoId = "cur")

            assertTrue(transport.sentFrames.any { it.contains("\"action\":\"queueVote\"") && it.contains("up1") })
            assertTrue(transport.sentFrames.any { it.contains("\"type\":\"reaction\"") && it.contains("🔥") })
            assertTrue(transport.sentFrames.any { it.contains("\"type\":\"karaokeSync\"") && it.contains("\"lineIndex\":3") })

            val reactionWaiter = launch {
                val reaction = withTimeout(2_000L) { client.reactions.first() }
                assertEquals("❤️", reaction.emoji)
                assertEquals("Alex", reaction.by)
            }
            transport.incoming.send("""{"type":"reaction","id":"r1","emoji":"❤️","by":"Alex","memberId":"m2","atMs":123}""")
            reactionWaiter.join()

            transport.incoming.send("""{"type":"karaokeSync","karaoke":{"enabled":true,"vocalLevel":0.1,"lineIndex":5,"positionMs":25000,"trackVideoId":"cur","updatedBy":"Host"}}""")
            withTimeout(2_000L) {
                while (client.karaokeSync.value?.lineIndex != 5) {
                    kotlinx.coroutines.delay(20L)
                }
            }
            assertEquals(PartyKaraokeSync(true, 0.1f, 5, 25_000L, "cur", "Host", 0L), client.karaokeSync.value)
        } finally {
            client.close()
        }
    }
}
