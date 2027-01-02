package io.music_assistant.client.ui.compose.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.music_assistant.client.ui.utils.LocalTelevision
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class)
@Config(sdk = [34])
class TelevisionSignInOptionsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun standardLoginIsReachableAndLateDiscoveryDoesNotStealRemoteFocus() {
        val available = mutableStateOf(false)
        val actions = mutableListOf<String>()
        rule.setContent {
            CompositionLocalProvider(LocalTelevision provides true) {
                Column {
                    TelevisionSignInOptions(available.value, { actions += "pair" }, { actions += "manual" }, {})
                }
            }
        }
        rule.onNodeWithText("Sign in with your phone").assertDoesNotExist()
        rule.onNodeWithText("Sign in").assertIsFocused().performKeyInput {
            pressKey(Key.DirectionCenter)
            pressKey(Key.DirectionDown)
        }
        rule.onNodeWithText("Change server").assertIsFocused()
        rule.runOnIdle { available.value = true }
        rule.onNodeWithText("Change server").assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNodeWithText("Other sign-in options").assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        rule.onNodeWithText("Sign in with your phone").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.runOnIdle { assertEquals(listOf("manual", "pair"), actions) }
    }
}
