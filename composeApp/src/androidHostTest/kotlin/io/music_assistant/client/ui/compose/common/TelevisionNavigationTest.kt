package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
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
import io.music_assistant.client.ui.compose.party.PartyInviteSheet
import io.music_assistant.client.ui.compose.party.PartySheetActions
import io.music_assistant.client.ui.compose.party.PartyViewModel
import io.music_assistant.client.ui.compose.home.FloatingBar
import io.music_assistant.client.ui.compose.home.FloatingBarLayout
import io.music_assistant.client.ui.compose.home.FloatingBarSemantics
import io.music_assistant.client.ui.compose.settings.SettingsItem
import io.music_assistant.client.ui.compose.settings.screens.LocalUpdatesTile
import io.music_assistant.client.ui.compose.settings.screens.SettingsMenuScreen
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.tvFocus
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
                    SettingsMenuScreen(false, false, { menu.value = false }, PaddingValues())
                }
            }
        }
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
