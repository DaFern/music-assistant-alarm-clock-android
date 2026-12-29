package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import io.music_assistant.client.data.model.client.AppMediaItemFixtures.track
import io.music_assistant.client.data.model.client.PlayerDataFixtures.playerData
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueue
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueueTrack
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.repository.Explicit
import io.music_assistant.client.data.repository.FakeAiRadioClient
import io.music_assistant.client.data.repository.FamilySession
import io.music_assistant.client.ui.utils.LocalTelevision
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class)
@Config(sdk = [34])
class FamilyControlsTest {
    @get:Rule
    val rule = createComposeRule()

    private val client = FakeAiRadioClient(mutableMapOf("player_queues/mark_explicit" to null))
    private val queue = listOf(track().toQueueTrack()).toQueue()
    private val current = mutableStateOf(queue.copy(info = queue.info.copy(active = true, currentExplicit = "detected")))

    private fun show(television: Boolean = false) {
        rule.setContent {
            val scope = rememberCoroutineScope()
            val session = remember { FamilySession(client, scope, GrantedScopes(setOf("*"))) { true } }
            CompositionLocalProvider(LocalFamily provides session, LocalTelevision provides television) {
                val transport = remember { FocusRequester() }
                Row {
                    FamilyControls(playerData(current.value), Color.Black, tvTransportFocus = transport.takeIf { television })
                    if (television) {
                        TextButton(onClick = {}, modifier = Modifier.focusRequester(transport)) { Text("Pause") }
                    }
                }
            }
        }
    }

    @Test
    fun tvRetainsFocusAcrossSaveAndRatingUpdateAndIgnoresRepeatPresses() {
        val response = CompletableDeferred<Unit>()
        client.holds["player_queues/mark_explicit"] = response
        current.value = queue.copy(info = queue.info.copy(active = true, currentExplicit = "unmarked"))
        show(television = true)
        val mark = rule.onNodeWithContentDescription("Mark explicit")
        mark.performSemanticsAction(SemanticsActions.RequestFocus)
        mark.performKeyInput { pressKey(Key.DirectionCenter) }
        mark.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle {
            assertEquals(1, client.sent.size)
            current.value = queue.copy(info = queue.info.copy(active = true, currentExplicit = "manual"))
        }
        val undo = rule.onNodeWithContentDescription("Undo explicit mark")
        undo.assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { response.complete(Unit) }
        undo.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNodeWithContentDescription("Family Guard off, turn on").assertIsFocused()
        rule.runOnIdle { assertEquals(1, client.sent.size) }
    }

    @Test
    fun tvFallsBackToTransportOnlyWhenTheRemovedButtonHadFocus() {
        show(television = true)
        val mark = rule.onNodeWithContentDescription("Mark as clean for everyone")
        mark.performSemanticsAction(SemanticsActions.RequestFocus)
        mark.assertIsFocused()
        val missing = queue.copy(info = queue.info.copy(active = true, currentExplicit = null))
        val original = current.value
        rule.runOnIdle { current.value = missing }
        rule.onNodeWithText("Pause").assertIsFocused()
        rule.runOnIdle { current.value = original }
        rule.onNodeWithText("Pause").assertIsFocused()
        mark.performSemanticsAction(SemanticsActions.RequestFocus)
        mark.performKeyInput { pressKey(Key.DirectionRight) }
        val guard = rule.onNodeWithContentDescription("Family Guard off, turn on")
        guard.assertIsFocused()
        rule.runOnIdle { current.value = missing }
        guard.assertIsFocused()
    }

    @Test
    fun phoneStillDisablesTheRatingWhileSaving() {
        val response = CompletableDeferred<Unit>()
        client.holds["player_queues/mark_explicit"] = response
        current.value = queue.copy(info = queue.info.copy(active = true, currentExplicit = "unmarked"))
        show()
        rule.onNodeWithContentDescription("Mark explicit").performClick().assertIsNotEnabled()
        rule.runOnIdle { response.complete(Unit) }
    }

    @Test
    fun tvBadgeColoursOnlyTheExplicitPrefix() {
        for (status in listOf(Explicit.MANUAL, Explicit.DETECTED)) {
            val title = "Song".withExplicitBadge(status, television = true)
            val chip = title.spanStyles.single()
            assertEquals(Color(0xFFE5484D), chip.item.background)
            assertEquals(Color.White, chip.item.color)
            assertEquals("E", title.text.substring(chip.start, chip.end).trim())
            assertEquals(" Song", title.text.substring(chip.end))
            assertEquals("🅴 Song", "Song".withExplicitBadge(status, television = false).text)
        }
        for (status in listOf(Explicit.CLEAN, Explicit.UNMARKED, null)) {
            val title = "Song".withExplicitBadge(status, television = true)
            assertEquals("Song", title.text)
            assertTrue(title.spanStyles.isEmpty())
        }
    }

    @Test
    fun redRequiresConfirmationAndGreenRestoresWithOneTap() {
        show()
        rule.onNodeWithContentDescription("Mark as clean for everyone").performClick()
        rule.onNodeWithText("Cancel").performClick()
        rule.runOnIdle { assertTrue(client.sent.isEmpty()) }
        rule.onNodeWithContentDescription("Mark as clean for everyone").performClick()
        rule.onNodeWithText("Mark as clean").performClick()
        rule.runOnIdle {
            assertEquals(JsonPrimitive(true), client.sent.single().args?.get("clean"))
            current.value = queue.copy(info = queue.info.copy(active = true, currentExplicit = "clean", familyMode = true))
        }
        rule.onNodeWithContentDescription("Family Guard on, turn off").assertIsDisplayed()
        rule.onNodeWithContentDescription("Restore automatic detection").performClick()
        rule.runOnIdle {
            assertEquals(2, client.sent.size)
            assertEquals(JsonPrimitive(false), client.sent.last().args?.get("clean"))
        }
    }

    @Test
    fun aNewRecordingDismissesTheOldConfirmation() {
        show()
        rule.onNodeWithContentDescription("Mark as clean for everyone").performClick()
        rule.onNodeWithText("Mark as clean").assertIsDisplayed()
        rule.runOnIdle {
            val next = listOf(track().toQueueTrack()).toQueue()
            current.value = next.copy(info = next.info.copy(id = queue.info.id, active = true, currentExplicit = "detected"))
        }
        rule.onNodeWithText("Mark as clean").assertDoesNotExist()
        rule.runOnIdle { assertTrue(client.sent.isEmpty()) }
    }
}
