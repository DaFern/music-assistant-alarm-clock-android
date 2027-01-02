package io.music_assistant.client.data.repository

import io.music_assistant.client.data.factory.MediaItemFactory
import io.music_assistant.client.data.factory.QueueFactory
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.model.server.ServerQueue
import io.music_assistant.client.utils.myJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FamilySessionTest {
    private val all = GrantedScopes(setOf("*"))
    private val supported = FamilyCapabilities(guard = true, ratings = true, editTrack = true, editPlaying = true, profile = true)
    private val ratings = "player_queues/track_ratings"
    private val edit = "player_queues/mark_track_explicit"
    private val playing = "player_queues/mark_explicit"
    private val guard = "player_queues/family_mode"
    private fun json(text: String): JsonObject = myJson.parseToJsonElement(text).jsonObject

    @Test
    fun queuePushIncludesGuardAndRatingAlongsideExistingAttributes() {
        val server = myJson.decodeFromString<ServerQueue>(
            """{"queue_id":"q","active":true,"extra_attributes":{"family_mode":true,"current_explicit":"clean","play_action_in_progress":true}}""",
        )
        val queue = QueueFactory(MediaItemFactory(FakeAiRadioClient(mutableMapOf()))).create(server)
        assertTrue(queue.active && queue.familyMode && queue.playActionInProgress)
        assertEquals("clean", queue.currentExplicit)
        assertNull(Explicit.parse("future"))
    }

    @Test
    fun coalescesDuplicateRecordingsAndSplitsPagesByExactSource() = runTest {
        val client = FakeAiRadioClient(mutableMapOf(ratings to "{}"))
        val session = FamilySession(client, this, all, supported) { true }
        repeat(51) { session.attach(Recording("one", "$it")) }
        session.attach(Recording("one", "1"))
        session.attach(Recording("two", "1"))
        session.attach(Recording("gone", "1"))
        session.detach(Recording("gone", "1"))
        advanceUntilIdle()
        assertEquals(listOf(50, 1, 1), client.sent.map { it.args!!.getValue("item_ids").jsonArray.size })
        assertEquals(json("""{"provider":"two","item_ids":["1"]}"""), client.sent.last().args)
    }

    @Test
    fun staleConfirmationCannotOverrideARefreshOrARecycledRow() = runTest {
        val client = FakeAiRadioClient(mutableMapOf(ratings to """{"1":{"status":"detected","revision":"a"}}""", edit to null))
        val session = FamilySession(client, this, all, supported) { true }
        backgroundScope.launch { session.listen() }
        val key = Recording("p", "1")
        val row = session.attach(key)
        advanceUntilIdle()
        val stale = checkNotNull(row.value)
        client.results[ratings] = """{"1":{"status":"detected","revision":"b"}}"""
        client.emitHint("refresh", "family_explicit")
        runCurrent()
        advanceUntilIdle()
        session.edit(key, stale)
        val current = checkNotNull(row.value)
        session.edit(key, current)
        session.edit(key, current)
        advanceUntilIdle()
        session.detach(key)
        session.edit(key, current)
        advanceUntilIdle()
        assertEquals(
            json("""{"provider":"p","item_id":"1","revision":"b","enabled":false,"clean":true}"""),
            client.sent.single { it.command == edit }.args,
        )
    }

    @Test
    fun lateReplyFromAnotherSessionIsDiscarded() = runTest {
        val client = FakeAiRadioClient(mutableMapOf(ratings to """{"1":{"status":"manual","revision":"a"}}"""))
        val hold = CompletableDeferred<Unit>()
        client.holds[ratings] = hold
        var current = true
        val session = FamilySession(client, this, all, supported) { current }
        val row = session.attach(Recording("p", "1"))
        advanceTimeBy(50)
        current = false
        hold.complete(Unit)
        session.guard("q", true)
        advanceUntilIdle()
        assertNull(row.value)
        assertEquals(listOf(ratings), client.sent.map { it.command })
    }

    @Test
    fun queueRequestsUseDisplayedItemAndOnlyOverridesSendClean() = runTest {
        val client = FakeAiRadioClient(mutableMapOf(playing to null, guard to null))
        val session = FamilySession(client, this, all, supported) { true }
        for (status in listOf(Explicit.UNMARKED, Explicit.MANUAL, Explicit.DETECTED, Explicit.CLEAN)) {
            session.editPlaying("q", "item", status)
            advanceUntilIdle()
        }
        session.guard("q", true)
        advanceUntilIdle()
        assertEquals(
            listOf(
                json("""{"queue_id":"q","queue_item_id":"item","enabled":true}"""),
                json("""{"queue_id":"q","queue_item_id":"item","enabled":false}"""),
                json("""{"queue_id":"q","queue_item_id":"item","enabled":false,"clean":true}"""),
                json("""{"queue_id":"q","queue_item_id":"item","enabled":true,"clean":false}"""),
                json("""{"queue_id":"q","enabled":true}"""),
            ),
            client.sent.map { it.args },
        )
        assertFalse(session.failed.value)
    }

    @Test
    fun missingScopesAndDeniedWritesDoNotRetry() = runTest {
        val client = FakeAiRadioClient(mutableMapOf())
        client.failures.add(guard)
        val limited = FamilySession(client, this, GrantedScopes(setOf("queues.control")), supported) { true }
        limited.editPlaying("q", "i", Explicit.DETECTED)
        limited.editPlaying("q", "i", Explicit.CLEAN)
        limited.guard("q", true)
        advanceUntilIdle()
        assertEquals(listOf(guard), client.sent.map { it.command })
        assertTrue(limited.failed.value)
    }

    @Test
    fun upstreamDoesNotReceiveFamilyReadsOrWritesEvenWithAdminScopes() = runTest {
        val client = FakeAiRadioClient(mutableMapOf())
        val session = FamilySession(client, this, all, FamilyCapabilities()) { true }
        session.attach(Recording("p", "1"))
        session.watchProfile("q") { error("No profile on upstream") }
        session.guard("q", true)
        session.editPlaying("q", "i", Explicit.UNMARKED)
        advanceUntilIdle()
        assertTrue(client.sent.isEmpty())
        assertFalse(session.failed.value)
    }

    @Test
    fun ratingsCanBeReadWithoutTheEditCommands() = runTest {
        val client = FakeAiRadioClient(mutableMapOf(ratings to """{"1":{"status":"manual","revision":"a"}}"""))
        val session = FamilySession(client, this, all, FamilyCapabilities(ratings = true)) { true }
        val key = Recording("p", "1")
        val row = session.attach(key)
        advanceUntilIdle()
        session.edit(key, checkNotNull(row.value))
        session.editPlaying("q", "i", Explicit.MANUAL)
        session.guard("q", false)
        advanceUntilIdle()
        assertEquals(listOf(ratings), client.sent.map { it.command })
    }

    @Test
    fun onlyNamedProfilesRevealNames() {
        assertEquals("Private", json("""{"status":"private","display_name":null}""").libraryLabel())
        assertEquals("Unknown", json("""{"status":"private","display_name":"Hidden"}""").libraryLabel())
        assertEquals("Shared", json("""{"status":"shared","display_name":null}""").libraryLabel())
        assertEquals("Family", json("""{"status":"named","display_name":"Family"}""").libraryLabel())
        assertEquals("Unknown", json("""{"status":"named","username":"Hidden"}""").libraryLabel())
    }
}
