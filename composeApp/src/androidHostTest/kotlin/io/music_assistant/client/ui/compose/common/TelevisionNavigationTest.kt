package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import io.music_assistant.client.data.model.client.PartyInvite
import io.music_assistant.client.data.model.client.PartySetting
import io.music_assistant.client.data.model.client.PartySettingInput
import io.music_assistant.client.data.model.client.PartySettings
import io.music_assistant.client.data.model.client.PlayerDataFixtures
import io.music_assistant.client.ui.compose.home.players.PlayerSelectionButton
import io.music_assistant.client.ui.compose.party.PartyInviteSheet
import io.music_assistant.client.ui.compose.party.PartySheetActions
import io.music_assistant.client.ui.compose.party.PartyViewModel
import io.music_assistant.client.ui.compose.party.SwitchRow
import io.music_assistant.client.ui.compose.home.FloatingBar
import io.music_assistant.client.ui.compose.home.FloatingBarLayout
import io.music_assistant.client.ui.compose.home.FloatingBarSemantics
import io.music_assistant.client.ui.compose.settings.SettingsItem
import io.music_assistant.client.ui.compose.settings.screens.LocalUpdatesTile
import io.music_assistant.client.ui.compose.settings.screens.SettingsMenuScreen
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.tvFocus
import io.music_assistant.sendspin.api.PlayerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w857dp-h482dp-land")
@OptIn(ExperimentalTestApi::class)
class TelevisionNavigationTest {
    @get:Rule val rule = createComposeRule()

    private fun press(label: String, key: Key) {
        rule.onNodeWithText(label).assertIsFocused().performKeyInput { pressKey(key) }
    }

    @Test
    fun `two column settings reaches updates with OK and remembers the submenu tile`() {
        val menu = mutableStateOf(true)
        val dialog = mutableStateOf(false)
        rule.setContent {
            val holder = rememberSaveableStateHolder()
            CompositionLocalProvider(
                LocalTelevision provides true,
                LocalUpdatesTile provides {
                    SettingsItem("Updates", "Check release", Icons.Default.Info) { dialog.value = true }
                    if (dialog.value) TvDialog({ dialog.value = false }) {
                        Text("Close", Modifier.tvFocus().clickable { dialog.value = false })
                    }
                },
            ) {
                if (menu.value) holder.SaveableStateProvider("menu") {
                    Box(Modifier.width(800.dp)) {
                        SettingsMenuScreen(true, false, { menu.value = false }, PaddingValues())
                    }
                }
            }
        }
        rule.onNodeWithText("Car (Android Auto / CarPlay)").assertDoesNotExist()
        val connection = rule.onNodeWithText("Connection").getUnclippedBoundsInRoot()
        val sendspin = rule.onNodeWithText("Sendspin Player").getUnclippedBoundsInRoot()
        assertEquals(connection.top, sendspin.top)
        assertEquals(connection.bottom, sendspin.bottom)
        press("Connection", Key.DirectionRight)
        press("Sendspin Player", Key.DirectionDown)
        press("Updates", Key.DirectionCenter)
        press("Close", Key.DirectionCenter)
        press("Updates", Key.DirectionLeft)
        press("Interface", Key.DirectionUp)
        press("Connection", Key.DirectionDown)
        press("Interface", Key.DirectionCenter)
        rule.onNodeWithText("Interface").assertDoesNotExist()
        rule.runOnIdle { menu.value = true }
        rule.onNodeWithText("Interface").assertIsFocused()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `TV split focus follows the outline and preserves badge contrast and link colour`() {
        val player = PlayerDataFixtures.playerData(
            name = "Living room",
            groupChildren = List(12) { PlayerDataFixtures.bind().copy(isBound = true) },
        ).copy(isLocal = true)
        rule.setContent {
            val inputMode = LocalInputModeManager.current
            LaunchedEffect(inputMode) { inputMode.requestInputMode(InputMode.Keyboard) }
            CompositionLocalProvider(LocalTelevision provides true) {
                MaterialTheme(colorScheme = darkColorScheme(primary = Color.White)) {
                    Box(Modifier.background(Color.Black)) {
                        PlayerSelectionButton(player, sendSpinState = PlayerState.Connecting(0), onGroup = {})
                    }
                }
            }
        }
        val group = rule.onNodeWithContentDescription("Group settings")
        group.performSemanticsAction(SemanticsActions.RequestFocus)
        val button = group.assertIsFocused().captureToImage().toPixelMap()
        assertTrue("Rounded end stays dark", button[button.width - 4, 3].red < 0.2f)
        assertTrue("Button fills on focus", button[button.width / 2, button.height / 4].red > 0.7f)
        val badge = rule.onNodeWithText("+12", useUnmergedTree = true).assertIsDisplayed().captureToImage().toPixelMap()
        val pixels = List(badge.width * badge.height) { badge[it % badge.width, it / badge.width].red }
        assertTrue("Light digits on a dark badge", pixels.any { it > 0.7f } && pixels.any { it < 0.3f })
        group.performKeyInput { pressKey(Key.DirectionLeft) }
        val main = rule.onNodeWithContentDescription("Current player: Living room").captureToImage().toPixelMap()
        assertTrue("Speaker focus stays inside the curve", main[3, 3].red < 0.2f)
        assertTrue("Speaker fills on focus", main[main.width / 2, main.height / 4].red > 0.7f)
        assertTrue("Connecting dot stays orange", (0 until main.width).any { x ->
            val pixel = main[x, main.height / 2]
            pixel.red > 0.8f && pixel.green in 0.4f..0.7f && pixel.blue < 0.2f
        })
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `focused guest access shows a white thumb on grey when off and green when on`() {
        val label = "Enable Guest Access via QR Code"
        val access = PartySetting("guest", label, null, PartySettingInput.Switch, "false")
        val checked = mutableStateOf(false)
        val highlight = Color(0xFF80DEEA)
        rule.setContent {
            val inputMode = LocalInputModeManager.current
            LaunchedEffect(inputMode) { inputMode.requestInputMode(InputMode.Keyboard) }
            CompositionLocalProvider(LocalTelevision provides true) {
                MaterialTheme(colorScheme = darkColorScheme(primary = highlight)) {
                    Box(Modifier.width(416.dp)) {
                        SwitchRow(access, checked.value, enabled = true) { checked.value = it }
                    }
                }
            }
        }
        val guest = rule.onNodeWithText(label)
        guest.performSemanticsAction(SemanticsActions.RequestFocus)
        fun checkSwitch(on: Boolean) {
            if (on) guest.assertIsOn() else guest.assertIsOff()
            val row = guest.assertIsFocused().captureToImage().toPixelMap()
            // Sample the two ends of the Material switch, well inside the curved edges.
            fun fromEnd(offset: Int) = row[row.width - with(rule.density) { offset.dp.roundToPx() }, row.height / 2]
            assertEquals("Row highlight", highlight, fromEnd(60))
            assertEquals("Thumb", Color.White, fromEnd(if (on) 16 else 36))
            val track = fromEnd(if (on) 36 else 16)
            assertEquals("Track", if (on) Color(0xFF176B42) else Color(0xFF39434D), track)
        }
        checkSwitch(false)
        press(label, Key.DirectionCenter)
        checkSwitch(true)
    }

    @Test
    fun `party keeps the invitation beside the remote speaker chooser and save`() {
        val access = PartySetting("guest", "Guest access", null, PartySettingInput.Switch, "true")
        val speakers = PartySettingInput.Choice(
            listOf(PartySettingInput.Option("a", "Kitchen"), PartySettingInput.Option("b", "Office")),
        )
        val speaker = PartySetting("player", "Speaker", null, speakers, "a")
        val state = mutableStateOf(
            PartyViewModel.State(
                invite = DataState.Data(PartyInvite.Open("https://example.com/join", "Party", "Scan to join")),
                settings = DataState.Data(PartySettings(access, listOf(speaker))),
            ),
        )
        var saved = false
        val actions = object : PartySheetActions {
            override fun setGuestAccess(on: Boolean) = error("Unexpected access change")
            override fun edit(setting: PartySetting, text: String) {
                state.value = state.value.copy(edits = mapOf(setting.key to text))
            }
            override fun saveSettings() { saved = state.value.pendingEdits?.get(speaker) == "b" }
        }
        rule.setContent {
            CompositionLocalProvider(LocalTelevision provides true) {
                PartyInviteSheet(state.value, actions) {}
            }
        }
        val qr = rule.onNodeWithContentDescription("QR code to join the party")
        val guest = rule.onNodeWithText("Guest access")
        assertTrue(qr.assertIsDisplayed().getUnclippedBoundsInRoot().left > guest.getUnclippedBoundsInRoot().right)
        press("Guest access", Key.DirectionDown)
        press("Speaker: Kitchen", Key.DirectionCenter)
        press("Kitchen", Key.DirectionDown)
        press("Office", Key.DirectionCenter)
        press("Speaker: Office", Key.DirectionDown)
        qr.assertIsDisplayed()
        press("Save", Key.DirectionCenter)
        rule.runOnIdle { assertTrue(saved) }
    }

    @Test
    fun `mini player reserves space and returns to the last browsing control`() {
        var opened = false
        rule.setContent {
            CompositionLocalProvider(LocalTelevision provides true) {
                FloatingBarLayout(floatingBar = {
                    FloatingBar(onExpand = { opened = it }) { _, _ -> Text("Player", Modifier.height(64.dp)) }
                }) {
                    Column {
                        for (title in listOf("One", "Two")) {
                            Text(title, Modifier.weight(1f).fillMaxWidth().tvFocus().clickable {})
                        }
                    }
                }
            }
        }
        val second = rule.onNodeWithText("Two")
        second.performSemanticsAction(SemanticsActions.RequestFocus)
        press("Two", Key.DirectionDown)
        val bar = rule.onNodeWithTag(FloatingBarSemantics.TAG)
        bar.assertIsDisplayed().assertIsFocused()
        assertTrue(second.getUnclippedBoundsInRoot().bottom <= bar.getUnclippedBoundsInRoot().top)
        bar.performKeyInput { pressKey(Key.DirectionUp) }
        press("Two", Key.DirectionDown)
        bar.performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { assertTrue(opened) }
    }
}
