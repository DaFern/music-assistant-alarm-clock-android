package io.music_assistant.client.ui.compose.settings

import io.music_assistant.client.ui.utils.tvFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.music_assistant.client.ui.compose.common.AccentButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.auth.AuthenticationManager
import io.music_assistant.client.auth.TvLoginResult
import io.music_assistant.client.auth.pairTelevision
import io.music_assistant.client.nav.BackHandler
import io.music_assistant.client.ui.compose.auth.AuthenticationViewModel
import io.music_assistant.client.ui.compose.common.LocalTvLoginSupported
import io.music_assistant.client.ui.compose.common.QrCode
import io.music_assistant.client.utils.AuthProcessState
import io.music_assistant.client.utils.SessionState
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun TelevisionConnect(
    viewModel: SettingsViewModel,
    connected: SessionState.Connected.Direct?,
    onManual: () -> Unit,
    onExitApp: () -> Unit,
) {
    val phoneSignIn = if (connected != null && LocalTvLoginSupported.current) {
        val providers by koinViewModel<AuthenticationViewModel>().providers.collectAsStateWithLifecycle()
        providers.any { it.type == "homeassistant" }
    } else false
    var pairing by remember(connected?.serverInfo?.serverId, connected?.connectionInfo, phoneSignIn) {
        mutableStateOf(false)
    }
    BackHandler(enabled = true) {
        when {
            pairing -> pairing = false
            connected != null -> viewModel.disconnect()
            else -> onExitApp()
        }
    }
    if (pairing) {
        PairingScreen(failed = connected?.authProcessState is AuthProcessState.Failed, onBack = { pairing = false })
        return
    }
    Row(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("MA Family", style = MaterialTheme.typography.displaySmall)
            Text(
                if (connected == null) "Choose your Music Assistant server"
                else connected.serverInfo?.name ?: connected.connectionInfo.host,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Column(
            Modifier.weight(1.2f).verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val focus = remember { FocusRequester() }
            if (connected == null) {
                val servers by viewModel.discoveredServers.collectAsStateWithLifecycle()
                val busy by viewModel.connectAttemptInFlight.collectAsStateWithLifecycle()
                val state by viewModel.sessionState.collectAsStateWithLifecycle()
                if (state is SessionState.Disconnected.Error) Text("Connection failed. Check the server address.")
                if (servers.isEmpty()) Text("Looking for servers on your network…")
                servers.forEachIndexed { index, server ->
                    val info = server.connection
                    AccentButton(
                        onClick = {
                            viewModel.attemptConnection(info.host, info.port.toString(), info.isTls, info.basePath)
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().then(if (index == 0) Modifier.focusRequester(focus) else Modifier),
                    ) { Text("${server.name} · ${info.host}:${info.port}") }
                }
                OutlinedButton(
                    onClick = onManual,
                    modifier = Modifier.fillMaxWidth().then(if (servers.isEmpty()) Modifier.focusRequester(focus) else Modifier).tvFocus(),
                ) { Text("More connection options") }
                LaunchedEffect(servers.isEmpty(), busy) { if (!busy) focus.requestFocus() }
            } else {
                if (connected.authProcessState is AuthProcessState.Failed) Text("Sign-in failed. Please try again.")
                TelevisionSignInOptions(phoneSignIn, { pairing = true }, onManual, viewModel::disconnect)
            }
        }
    }
}

@Composable
internal fun TelevisionSignInOptions(
    phoneSignIn: Boolean,
    onPair: () -> Unit,
    onManual: () -> Unit,
    onDisconnect: () -> Unit,
) {
    // Keep the focus target stable if discovery finishes after the user moved to Change server.
    val focus = remember { FocusRequester() }
    AccentButton(
        onClick = if (phoneSignIn) onPair else onManual,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    ) { Text(if (phoneSignIn) "Sign in with your phone" else "Sign in") }
    if (phoneSignIn) {
        OutlinedButton(onClick = onManual, modifier = Modifier.fillMaxWidth().tvFocus()) {
            Text("Other sign-in options")
        }
    }
    OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth().tvFocus()) { Text("Change server") }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun PairingScreen(failed: Boolean, onBack: () -> Unit) {
    val client = koinInject<ServiceClient>()
    val manager = koinInject<AuthenticationManager>()
    var code by remember { mutableStateOf<Pair<String, String>?>(null) }
    var result by remember { mutableStateOf<TvLoginResult?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        result = pairTelevision(client, manager) { url, pin -> code = url to pin }
        code = null
    }
    Row(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Sign in with your phone", style = MaterialTheme.typography.headlineMedium)
            Text(
                when (result) {
                    TvLoginResult.Unavailable -> "Phone sign-in needs an updated MA Family server with Home Assistant enabled."
                    TvLoginResult.Expired -> "This code has expired. Go back to get a new one."
                    TvLoginResult.Failed -> "Pairing stopped. Check your connection and try again."
                    TvLoginResult.Submitted -> if (failed) "Sign-in failed. Go back to try again." else "Finishing sign-in…"
                    null -> if (code == null) "Getting a code…" else
                        "Scan with your phone camera on the same network. Sign in with Home Assistant and confirm this number within 3 minutes."
                },
            )
            code?.let { Text(it.second, style = MaterialTheme.typography.displaySmall) }
            OutlinedButton(onClick = onBack, modifier = Modifier.focusRequester(focus).tvFocus()) {
                Text(if (result == null) "Cancel" else "Back")
            }
        }
        code?.let { QrCode(it.first, "Scan to sign in", Modifier.size(276.dp)) }
    }
}
