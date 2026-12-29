package io.music_assistant.client.ui.compose.home.players

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.music_assistant.client.data.model.client.AppMediaItemFixtures
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.PlayerDataFixtures
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueue
import io.music_assistant.client.data.model.client.PlayerDataFixtures.toQueueTrack
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.ui.compose.common.LocalGrantedScopes
import io.music_assistant.client.support.get
import io.music_assistant.client.support.rules.createTestRuleChain
import io.music_assistant.client.ui.compose.common.rememberToastState
import io.music_assistant.client.ui.compose.home.CollapsibleQueueSemantics
import io.music_assistant.client.ui.compose.home.HomeScreenViewModel
import io.music_assistant.client.ui.utils.LocalTelevision
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.action_pause
import musicassistantclient.composeapp.generated.resources.cd_more
import musicassistantclient.composeapp.generated.resources.cd_favorite
import musicassistantclient.composeapp.generated.resources.cd_autoplay_off
import musicassistantclient.composeapp.generated.resources.cd_mute
import musicassistantclient.composeapp.generated.resources.media_action_next
import musicassistantclient.composeapp.generated.resources.media_action_previous
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.stopKoin
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w857dp-h482dp-land")
class TelevisionPlayerTest {
    private val compose = createComposeRule()

    // Other Compose tests can leave their application in the shared Robolectric process.
    // Install the fake player services before the activity starts and dispose them last.
    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() = stopKoin()
    }).around(createTestRuleChain()).around(compose)

    @Test
    fun `remote starts on pause and traverses transport without entering the queue`() {
        val tracks = listOf("First", "Second").map { AppMediaItemFixtures.track(name = it).toQueueTrack() }
        show(PlayerDataFixtures.playerData(tracks.toQueue()))

        val pause = compose.onNodeWithContentDescription(Res.string.action_pause.get())
        pause.assertIsDisplayed().assertIsFocused()
        val art = compose.onNodeWithTag(FullPlayerSemantics.ARTWORK_TAG).getUnclippedBoundsInRoot()
        val queue = compose.onNodeWithTag(CollapsibleQueueSemantics.QUEUE_TAG).getUnclippedBoundsInRoot()
        assertTrue(art.right - art.left >= 120.dp && art.right < queue.left)
        assertTrue(pause.getUnclippedBoundsInRoot().right < queue.left)
        pause.performKeyInput { pressKey(Key.DirectionRight) }
        compose.onNodeWithContentDescription(Res.string.media_action_next.get())
            .assertIsFocused().performKeyInput { pressKey(Key.DirectionLeft) }
        pause.assertIsFocused().performKeyInput { pressKey(Key.DirectionLeft) }
        compose.onNodeWithContentDescription(Res.string.media_action_previous.get()).assertIsFocused()
    }

    @Test
    fun `up from favorite skips metadata and down from autoplay restores favorite`() {
        val track = AppMediaItemFixtures.track().copy(uri = "library://track/1")
        show(PlayerDataFixtures.playerData(listOf(track.toQueueTrack()).toQueue()), GrantedScopes(setOf("library.write")))
        val favorite = compose.onNodeWithContentDescription(Res.string.cd_favorite.get())
        favorite.performSemanticsAction(SemanticsActions.RequestFocus)
        favorite.assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        compose.onNodeWithContentDescription(Res.string.cd_autoplay_off.get())
            .assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        favorite.assertIsFocused()
    }

    @Test
    fun `volume opens from the remote menu`() {
        show(PlayerDataFixtures.playerData(listOf(AppMediaItemFixtures.track().toQueueTrack()).toQueue()))
        val more = compose.onNodeWithContentDescription(Res.string.cd_more.get())
        more.performSemanticsAction(SemanticsActions.RequestFocus)
        more.performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNodeWithText("Volume").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.onNodeWithText("Left / Right to adjust", substring = true).assertIsDisplayed()
        val mute = compose.onNodeWithContentDescription(Res.string.cd_mute.get())
        mute.performKeyInput { pressKey(Key.DirectionUp) }
        mute.assertIsFocused()
    }

    @Test
    fun `empty player focuses collapse instead of disabled play`() {
        show(PlayerDataFixtures.playerData())
        compose.onNodeWithContentDescription("Collapse").assertIsFocused()
    }

    private fun show(player: PlayerData, scopes: GrantedScopes = GrantedScopes.NONE) {
        compose.setContent {
            CompositionLocalProvider(LocalTelevision provides true, LocalGrantedScopes provides scopes) {
                PlayersPager(
                    playerPagerState = rememberPagerState(pageCount = { 1 }),
                    state = HomeScreenViewModel.PlayersState.Data(listOf(player)),
                    homeScreenViewModel = koinViewModel(),
                    actionsViewModel = koinViewModel(),
                    dspSettingsViewModel = koinViewModel(),
                    providerViewModel = koinViewModel(),
                    queueDjViewModel = koinViewModel(),
                    expanded = true,
                    onClose = {},
                    contentPadding = PaddingValues(),
                    toastState = rememberToastState(),
                    navigateToItem = {},
                    onSelectPlayer = {},
                    onGroupPlayer = {},
                )
            }
        }
    }
}
