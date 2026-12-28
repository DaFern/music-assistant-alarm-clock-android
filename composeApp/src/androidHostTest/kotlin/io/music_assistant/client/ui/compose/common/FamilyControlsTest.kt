package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.music_assistant.client.data.model.client.AppMediaItemFixtures.track
import io.music_assistant.client.data.model.client.PlayerDataFixtures.playerData
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueue
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueueTrack
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.repository.FakeAiRadioClient
import io.music_assistant.client.data.repository.FamilySession
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyControlsTest {
    @get:Rule
    val rule = createComposeRule()

    private val client = FakeAiRadioClient(mutableMapOf("player_queues/mark_explicit" to null))
    private val queue = listOf(track().toQueueTrack()).toQueue()
    private val current = mutableStateOf(queue.copy(info = queue.info.copy(active = true, currentExplicit = "detected")))

    private fun show() {
        rule.setContent {
            val scope = rememberCoroutineScope()
            val session = remember { FamilySession(client, scope, GrantedScopes(setOf("*"))) { true } }
            CompositionLocalProvider(LocalFamily provides session) {
                Row { FamilyControls(playerData(current.value), Color.Black) }
            }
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
