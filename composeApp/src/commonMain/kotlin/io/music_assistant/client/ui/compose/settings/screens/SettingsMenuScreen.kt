package io.music_assistant.client.ui.compose.settings.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import io.music_assistant.client.ui.utils.LocalTelevision
import androidx.compose.ui.unit.dp
import io.music_assistant.client.ui.compose.settings.AppSettingsNav
import io.music_assistant.client.ui.compose.settings.SettingsItem
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.settings_about
import musicassistantclient.composeapp.generated.resources.settings_about_subtitle
import musicassistantclient.composeapp.generated.resources.settings_car
import musicassistantclient.composeapp.generated.resources.settings_car_subtitle
import musicassistantclient.composeapp.generated.resources.settings_connection
import musicassistantclient.composeapp.generated.resources.settings_connection_subtitle
import musicassistantclient.composeapp.generated.resources.settings_interface
import musicassistantclient.composeapp.generated.resources.settings_interface_subtitle
import musicassistantclient.composeapp.generated.resources.settings_local_player
import musicassistantclient.composeapp.generated.resources.settings_local_player_subtitle
import musicassistantclient.composeapp.generated.resources.settings_logs
import musicassistantclient.composeapp.generated.resources.settings_logs_subtitle
import musicassistantclient.composeapp.generated.resources.settings_tap
import musicassistantclient.composeapp.generated.resources.settings_tap_subtitle
import org.jetbrains.compose.resources.stringResource

// Only the Android distribution supplies a package installer.
internal val LocalUpdatesTile = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }

@Composable
fun SettingsMenuScreen(
    showCarSettings: Boolean,
    showTapSettings: Boolean,
    navigateTo: (AppSettingsNav) -> Unit,
    contentPadding: PaddingValues,
) {
    val updates = LocalUpdatesTile.current
    val television = LocalTelevision.current
    Surface(Modifier.fillMaxSize()) {
        val tiles = buildMap<String, @Composable () -> Unit> {
            put("connection") {
                SettingsItem(
                    stringResource(Res.string.settings_connection),
                    subtitle = stringResource(Res.string.settings_connection_subtitle),
                    icon = Icons.Default.Lan,
                    onClick = { navigateTo(AppSettingsNav.Connection) },
                )
            }

            put("sendspin") {
                SettingsItem(
                    stringResource(Res.string.settings_local_player),
                    subtitle = stringResource(Res.string.settings_local_player_subtitle),
                    icon = Icons.Default.Tune,
                    onClick = { navigateTo(AppSettingsNav.Sendspin) },
                )
            }

            if (showCarSettings && !television) {
                put("car") {
                    SettingsItem(
                        stringResource(Res.string.settings_car),
                        subtitle = stringResource(Res.string.settings_car_subtitle),
                        icon = Icons.Default.DirectionsCar,
                        onClick = { navigateTo(AppSettingsNav.Car) },
                    )
                }
            }

            put("interface") {
                SettingsItem(
                    stringResource(Res.string.settings_interface),
                    subtitle = stringResource(Res.string.settings_interface_subtitle),
                    icon = Icons.Default.Palette,
                    onClick = { navigateTo(AppSettingsNav.Interface) },
                )
            }

            if (showTapSettings) {
                put("tap") {
                    SettingsItem(
                        stringResource(Res.string.settings_tap),
                        subtitle = stringResource(Res.string.settings_tap_subtitle),
                        icon = Icons.Default.TouchApp,
                        onClick = { navigateTo(AppSettingsNav.Tap) },
                    )
                }
            }

            if (updates != null) {
                put("family-updates", updates)
            }

            put("about") {
                SettingsItem(
                    stringResource(Res.string.settings_about),
                    subtitle = stringResource(Res.string.settings_about_subtitle),
                    icon = Icons.Default.Info,
                    onClick = { navigateTo(AppSettingsNav.About) },
                )
            }

            put("logs") {
                SettingsItem(
                    stringResource(Res.string.settings_logs),
                    subtitle = stringResource(Res.string.settings_logs_subtitle),
                    icon = Icons.Default.History,
                    onClick = { navigateTo(AppSettingsNav.Logs) },
                )
            }
        }
        if (television) {
            TelevisionSettingsGrid(tiles, contentPadding)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 320.dp),
                contentPadding = contentPadding + PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                tiles.forEach { (id, tile) ->
                    item(key = id.takeIf { it == "family-updates" }) { tile() }
                }
            }
        }
    }
}

// Keep the small, variable set of tiles composed so even an off-screen destination can
// accept a focus request. Restore by key when the available tiles change.
@Composable
private fun TelevisionSettingsGrid(tiles: Map<String, @Composable () -> Unit>, padding: PaddingValues) {
    val ids = tiles.keys.toList()
    val requests = remember(ids) { ids.map { FocusRequester() } }
    var last by rememberSaveable { mutableStateOf("connection") }
    Column(
        Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for (start in ids.indices step 2) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (index in start..start + 1) {
                    if (index !in ids.indices) {
                        Spacer(Modifier.weight(1f))
                        continue
                    }
                    val id = ids[index]
                    Box(
                        Modifier.weight(1f).fillMaxHeight().focusRequester(requests[index])
                            .onFocusChanged { if (it.isFocused) last = id }
                            .focusProperties {
                                left = if (index > start) requests[start] else FocusRequester.Cancel
                                right = if (index == start) requests.getOrNull(index + 1) ?: FocusRequester.Cancel
                                    else FocusRequester.Cancel
                                up = requests.getOrNull(index - 2) ?: FocusRequester.Default
                                down = if (start + 2 < ids.size) requests[minOf(index + 2, ids.lastIndex)]
                                    else FocusRequester.Cancel
                            },
                        propagateMinConstraints = true,
                    ) { tiles.getValue(id)() }
                }
            }
        }
    }
    LaunchedEffect(ids) { requests[ids.indexOf(last).coerceAtLeast(0)].requestFocus() }
}
