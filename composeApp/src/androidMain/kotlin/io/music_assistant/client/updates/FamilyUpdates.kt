package io.music_assistant.client.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.music_assistant.client.ui.compose.settings.SettingsItem
import io.music_assistant.client.ui.compose.settings.screens.LocalUpdatesTile
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.tvInk
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DAY = 86_400_000L

private class UpdateState(context: Context) {
    private val prefs = context.getSharedPreferences("family-updates", Context.MODE_PRIVATE)
    @Suppress("DEPRECATION")
    private val installed = context.packageManager.getPackageInfo(context.packageName, 0)
    val version = installed.versionName.orEmpty()
    var latest by mutableStateOf<FamilyRelease?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var message by mutableStateOf("Check for updates")
        private set
    var downloading by mutableStateOf(false)

    private fun parse(json: String) = latestRelease(json, installed.longVersionCode, Build.SUPPORTED_ABIS.toList())

    suspend fun check(manual: Boolean) {
        if (checking || downloading) return
        checking = true
        try {
            val age = System.currentTimeMillis() - prefs.getLong("checked", 0)
            val cached = if (!manual && age in 0 until DAY) prefs.getString("release", null) else null
            val json = cached ?: withContext(Dispatchers.IO) { fetchLatestRelease() }
            latest = parse(json)
            if (cached == null) {
                prefs.edit().putString("release", json).putLong("checked", System.currentTimeMillis()).apply()
            }
            message = latest?.let { "Update available: ${it.version}" } ?: "You’re up to date"
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: UnsupportedOperationException) {
            latest = null
            message = "No compatible APK for this device"
        } catch (_: Exception) {
            latest = null
            message = "Couldn’t check GitHub. Try again later."
        } finally {
            checking = false
        }
    }
}

@Composable
fun ProvideFamilyUpdates(content: @Composable () -> Unit) {
    val app = LocalContext.current.applicationContext
    val state = remember(app) { UpdateState(app) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(state, lifecycle) {
        withContext(Dispatchers.IO) {
            File(app.cacheDir, "family-updates").listFiles()?.forEach {
                if (it.lastModified() < System.currentTimeMillis() - DAY) it.delete()
            }
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                state.check(manual = false)
                delay(DAY)
            }
        }
    }
    val tile: @Composable () -> Unit = {
        var open by rememberSaveable { mutableStateOf(false) }
        SettingsItem(
            title = "Updates",
            subtitle = if (state.checking) "Checking GitHub…" else state.message,
            icon = Icons.Default.SystemUpdate,
            onClick = { open = true },
        )
        if (open) UpdatesDialog(state) { open = false }
    }
    CompositionLocalProvider(LocalUpdatesTile provides tile, content = content)
}

@Composable
private fun UpdatesDialog(state: UpdateState, dismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        allowed = context.packageManager.canRequestPackageInstalls()
        if (!allowed) error = "Allow MA Family to install unknown apps in Android settings to continue."
    }
    val release = state.latest
    val busy = state.checking || state.downloading
    Dialog(onDismissRequest = dismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("MA Family updates", style = MaterialTheme.typography.headlineSmall)
                Text("Installed: ${state.version}")
                Text(if (state.checking) "Checking GitHub…" else state.message)
                if (release != null && !state.checking) {
                    if (release.notes.isNotBlank()) {
                        Text("What’s new", style = MaterialTheme.typography.titleMedium)
                        Text(
                            release.notes,
                            modifier = Modifier.heightIn(max = 116.dp).verticalScroll(rememberScrollState()),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    when {
                        state.downloading -> {
                            Text(if (progress == 100) "Verifying update…" else "Downloading… $progress%")
                            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                        }
                        !allowed -> UpdateButton("Allow installation", initial = true) {
                            try {
                                error = null
                                permission.launch(
                                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                                )
                            } catch (_: Exception) {
                                error = "Open Android settings → Install unknown apps → MA Family."
                            }
                        }
                        else -> UpdateButton("Download and install", initial = true) {
                            if (state.downloading) return@UpdateButton
                            error = null
                            progress = 0
                            scope.launch {
                                state.downloading = true
                                try {
                                    val apk = withContext(Dispatchers.IO) {
                                        release.download(context.applicationContext) { progress = it }
                                    }
                                    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                        apk.delete()
                                        error = "Return to MA Family and try again to start installation."
                                        return@launch
                                    }
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW)
                                            .setDataAndType(uri, "application/vnd.android.package-archive")
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                    )
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: IllegalArgumentException) {
                                    error = "Update verification failed. Nothing was installed."
                                } catch (_: Exception) {
                                    allowed = context.packageManager.canRequestPackageInstalls()
                                    error = "Couldn’t download or open the update. Check your connection and Android settings."
                                } finally {
                                    state.downloading = false
                                }
                            }
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!busy) {
                    UpdateButton("Check for updates", initial = release == null) {
                        error = null
                        scope.launch { state.check(manual = true) }
                    }
                }
                UpdateButton(if (state.downloading) "Cancel" else "Close", initial = busy, onClick = dismiss)
            }
        }
    }
}

@Composable
private fun UpdateButton(label: String, initial: Boolean, onClick: () -> Unit) {
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val tv = LocalTelevision.current
    Button(
        modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { focused = it.isFocused },
        colors = if (tv && focused) ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.primary.tvInk(),
        ) else if (tv) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors(),
        onClick = onClick,
    ) { Text(label) }
    LaunchedEffect(initial) {
        if (initial && tv) requester.requestFocus()
    }
}
