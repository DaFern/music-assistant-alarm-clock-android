package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.music_assistant.client.data.model.client.AppMediaItemFixtures.track
import io.music_assistant.client.data.model.client.PlayerDataFixtures.playerData
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueue
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueueTrack
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.repository.Explicit
import io.music_assistant.client.data.repository.FakeAiRadioClient
import io.music_assistant.client.data.repository.FamilyCapabilities
import io.music_assistant.client.data.repository.FamilySession
import io.music_assistant.client.ui.compose.common.items.MediaItemLabels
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class)
@Config(sdk = [34])
class FamilyControlsTest {
    @get:Rule
    val rule = createComposeRule()

    private val client = FakeAiRadioClient(mutableMapOf("player_queues/mark_explicit" to null))
    private val queue = listOf(track().toQueueTrack()).toQueue()
    private val current = mutableStateOf(queue.copy(info = queue.info.copy(active = true, currentExplicit = "detected")))

    private val supported = FamilyCapabilities(guard = true, editPlaying = true)

    private fun show(
        television: Boolean = false,
        capabilities: FamilyCapabilities = supported,
    ) {
        rule.setContent {
            val scope = rememberCoroutineScope()
            val session = remember { FamilySession(client, scope, GrantedScopes(setOf("*")), capabilities) { true } }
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
    fun unsupportedControlsStayHiddenEvenWithARatingInTheQueue() {
        show(television = true, capabilities = FamilyCapabilities(profile = true))
        rule.onNodeWithContentDescription("Family Guard off, turn on").assertDoesNotExist()
        rule.onNodeWithContentDescription("Mark as clean for everyone").assertDoesNotExist()
        rule.onNodeWithText("Pause").assertIsDisplayed()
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
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun tvGuardShowsSlashOrGreenTickWhileTheRemoteStaysOnIt() {
        rule.setContent {
            val mode = LocalInputModeManager.current
            LaunchedEffect(mode) { mode.requestInputMode(InputMode.Keyboard) }
            val scope = rememberCoroutineScope()
            val session = remember { FamilySession(client, scope, GrantedScopes(setOf("*")), supported) { true } }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color.White)) {
                CompositionLocalProvider(LocalFamily provides session, LocalTelevision provides true) {
                    Row { FamilyControls(playerData(current.value), Color.White) }
                }
            }
        }
        val off = rule.onNodeWithContentDescription("Family Guard off, turn on")
        val on = rule.onNodeWithContentDescription("Family Guard on, turn off")
        fun PixelMap.hasGreenTick(): Boolean {
            val cx = width / 2 + with(rule.density) { 8.dp.roundToPx() }
            val cy = height / 2 + with(rule.density) { 8.dp.roundToPx() }
            val radius = with(rule.density) { 5.dp.roundToPx() }
            val colours = (cx - radius..cx + radius).map { this[it, cy] }
            return colours.any { it.green > it.red + 0.3f } && colours.any { it.green < 0.3f }
        }
        off.performSemanticsAction(SemanticsActions.RequestFocus)
        val crossed = off.assertIsFocused().captureToImage().toPixelMap()
        assertTrue("Slash crosses the face", crossed[crossed.width / 2, crossed.height / 2].red < 0.25f)
        assertTrue(!crossed.hasGreenTick())
        rule.runOnIdle { current.value = current.value.copy(info = current.value.info.copy(familyMode = true)) }
        val checked = on.assertIsFocused().captureToImage().toPixelMap()
        assertTrue("Slash disappears", checked[checked.width / 2, checked.height / 2].red > 0.7f)
        assertTrue("Tick contrasts with its green disc", checked.hasGreenTick())
        on.performKeyInput { pressKey(Key.DirectionLeft) }
        rule.onNodeWithContentDescription("Mark as clean for everyone").assertIsFocused()
        assertTrue(on.captureToImage().toPixelMap().hasGreenTick())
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
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun explicitChipFitsBeforeLongTitlesAndDisappearsWhenClean() {
        val rating = mutableStateOf<Explicit?>(Explicit.MANUAL)
        val song = "About Us (Extended Version)"
        rule.setContent {
            Row(Modifier.width(140.dp)) {
                MediaItemLabels(title = song, subtitle = null, reserveSubtitleLine = false, rating = rating.value)
            }
        }
        fun layout(text: String): TextLayoutResult {
            val results = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(text).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            return results.single()
        }
        for (status in listOf(Explicit.MANUAL, Explicit.DETECTED)) {
            rule.runOnIdle { rating.value = status }
            val label = layout("Explicit")
            assertEquals("Explicit".length, label.getLineEnd(0, visibleEnd = true))
            assertTrue(!label.isLineEllipsized(0))
            assertTrue(label.getLineRight(0) - label.getLineLeft(0) <= label.size.width + 0.5f)
            assertTrue(layout(song).isLineEllipsized(0))
        }
        val chip = rule.onNodeWithText("Explicit").captureToImage().toPixelMap()
        val pixels = (0 until chip.height).flatMap { y -> (0 until chip.width).map { x -> chip[x, y] } }
        assertTrue("Red background", pixels.count { it.red > 0.7f && it.green < 0.3f && it.blue < 0.3f } > pixels.size / 2)
        assertTrue("White lettering", pixels.any { it.red > 0.9f && it.green > 0.9f && it.blue > 0.9f })
        for (status in listOf(Explicit.CLEAN, Explicit.UNMARKED, null)) {
            rule.runOnIdle { rating.value = status }
            rule.onNodeWithText("Explicit").assertDoesNotExist()
            rule.onNodeWithText(song).assertIsDisplayed()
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
