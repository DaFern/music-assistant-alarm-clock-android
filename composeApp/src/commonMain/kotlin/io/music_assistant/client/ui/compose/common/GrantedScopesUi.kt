package io.music_assistant.client.ui.compose.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.data.MainDataSource
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.repository.FamilyCapabilities
import io.music_assistant.client.data.repository.discoverFamilyCapabilities
import io.music_assistant.client.utils.HttpClientFactory
import io.music_assistant.client.utils.SessionState
import io.music_assistant.client.utils.connectionInfo
import org.koin.compose.koinInject

/**
 * What the signed-in user may do. Every surface that offers a write action reads it, so the
 * gate is not threaded through each screen. Fails closed when nothing provides it.
 */
val LocalGrantedScopes = compositionLocalOf { GrantedScopes.NONE }
internal val LocalTvLoginSupported = compositionLocalOf { false }

@Composable
private fun rememberCapabilities(api: ServiceClient, viewer: SessionState.Connected?): FamilyCapabilities {
    val server = viewer?.serverInfo ?: return FamilyCapabilities()
    val direct = viewer.connectionInfo
    val proxy = if (direct == null) api.webRTCHttpProxy ?: return FamilyCapabilities() else null
    val factory = koinInject<HttpClientFactory>()
    // Replace the state holder immediately on a switch, even if the old HTTP request finishes late.
    var capabilities by remember(server.serverId, direct, proxy) { mutableStateOf(FamilyCapabilities()) }
    LaunchedEffect(server.serverId, direct, proxy) {
        capabilities = discoverFamilyCapabilities(direct, proxy, factory)
    }
    return capabilities
}

/** Exposes [MainDataSource.grantedScopes] via [LocalGrantedScopes]. Provide near the app root. */
@Composable
fun ProvideGrantedScopes(content: @Composable () -> Unit) {
    val scopes by koinInject<MainDataSource>().grantedScopes.collectAsStateWithLifecycle()
    val api = koinInject<ServiceClient>()
    val state by api.sessionState.collectAsStateWithLifecycle()
    val viewer = state as? SessionState.Connected
    val capabilities = rememberCapabilities(api, viewer)
    val family = rememberFamilySession(api, viewer, scopes, capabilities)
    CompositionLocalProvider(
        LocalGrantedScopes provides scopes,
        LocalFamily provides family,
        LocalTvLoginSupported provides capabilities.tvLogin,
        content = content,
    )
}
