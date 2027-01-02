package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.NoAccounts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.music_assistant.client.api.ServiceClient
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.data.model.client.activeItemId
import io.music_assistant.client.data.model.client.items.Track
import io.music_assistant.client.data.model.server.GrantedScopes
import io.music_assistant.client.data.repository.Explicit
import io.music_assistant.client.data.repository.FamilyCapabilities
import io.music_assistant.client.data.repository.FamilySession
import io.music_assistant.client.data.repository.Rating
import io.music_assistant.client.data.repository.recording
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.rememberTvFocus
import io.music_assistant.client.ui.utils.tvFocus
import io.music_assistant.client.ui.utils.tvInk
import io.music_assistant.client.utils.DataConnectionState
import io.music_assistant.client.utils.SessionState
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.cd_explicit
import org.jetbrains.compose.resources.stringResource

internal val LocalFamily = compositionLocalOf<FamilySession?> { null }

@Composable
internal fun rememberFamilySession(
    api: ServiceClient,
    viewer: SessionState.Connected?,
    scopes: GrantedScopes,
    capabilities: FamilyCapabilities,
): FamilySession? {
    if (viewer == null || !capabilities.hasQueueFeatures) return null
    val ready by api.isReadyForCommands.collectAsStateWithLifecycle()
    if (!ready || viewer.dataConnectionState !is DataConnectionState.Authenticated ||
        viewer.user?.userId.isNullOrBlank()
    ) return null
    // Scope just these requests to the viewer, without resetting the navigation tree.
    return key(viewer, scopes, capabilities) {
        val scope = rememberCoroutineScope()
        val session = remember {
            FamilySession(api, scope, scopes, capabilities) {
                api.isReadyForCommands.value && api.sessionState.value === viewer
            }
        }
        LaunchedEffect(session) { session.listen() }
        val failed by session.failed.collectAsStateWithLifecycle()
        if (failed) {
            val close = { session.failed.value = false }
            AlertDialog(
                onDismissRequest = close,
                text = { Text("Could not confirm the change. Check the current state before trying again.") },
                confirmButton = { TextButton(modifier = Modifier.tvFocus(), onClick = close) { Text("OK") } },
            )
        }
        session
    }
}

@Composable
internal fun libraryName(player: PlayerData): String? {
    val session = LocalFamily.current ?: return null
    if (!session.canReadProfile) return null
    if (player.externalSource != null) return "External"
    val queue = player.queueInfo ?: return null
    if (!queue.active || queue.itemCount == 0) return "None"
    var label by remember(session, queue.id, queue.activeItemId) { mutableStateOf("Unknown") }
    LaunchedEffect(session, queue.id, queue.activeItemId) {
        session.watchProfile(queue.id) { label = it }
    }
    return label
}

@Composable
internal fun ratingFor(track: Track): Rating? {
    val session = LocalFamily.current ?: return null
    if (!session.canRead) return null
    val recording = track.recording() ?: return null
    var rating by remember(session, recording) { mutableStateOf<Rating?>(null) }
    LaunchedEffect(session, recording) {
        val source = session.attach(recording)
        try {
            source.collect { rating = it }
        } finally {
            session.detach(recording)
        }
    }
    return rating
}

internal fun Track.effectiveRating(rating: Rating?): Explicit? =
    if (isExplicit && rating?.status != Explicit.CLEAN) Explicit.DETECTED else rating?.status

private val explicitTint = Color(0xFFE5484D)

/** Keep the chip intact when the title wraps or ellipsizes, and scroll both together in players. */
@Composable
internal fun MediaTitle(
    text: String,
    rating: Explicit?,
    style: TextStyle,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = 1,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(
            5.dp,
            if (textAlign == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rating?.marked == true) {
            Text(
                text = stringResource(Res.string.cd_explicit),
                modifier = Modifier.background(Color(0xFFD83C21), RoundedCornerShape(5.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
        Text(
            text = text,
            style = style,
            fontWeight = fontWeight,
            color = color,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal val PlayerData.playingRating: Explicit?
    get() {
        val queue = queueInfo ?: return null
        val currentId = queue.activeItemId ?: return null
        if (!queue.active || externalSource != null) return null
        // Player and queue pushes are independent. Do not put an edit for the next
        // recording beside the previous title while the two updates are in flight.
        val displayedId = player.currentMedia?.queueItemId
        if (displayedId != null && currentId != displayedId) return null
        return Explicit.parse(queue.currentExplicit)
    }

private val allowedTint = Color(0xFF22A65B)

@Composable
private fun RatingButton(
    status: Explicit,
    title: String,
    enabled: Boolean,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    saving: Boolean = false,
    confirmationKey: Any? = null,
    save: () -> Unit,
) {
    var confirming by remember(status, enabled, saving, confirmationKey) { mutableStateOf(false) }
    val label = when (status) {
        Explicit.UNMARKED -> "Mark explicit"
        Explicit.MANUAL -> "Undo explicit mark"
        Explicit.DETECTED -> "Mark as clean for everyone"
        Explicit.CLEAN -> "Restore automatic detection"
    }
    IconButton(
        modifier = modifier.size(size).tvFocus(),
        // Disabling a focused TV button drops D-pad focus for the whole player.
        enabled = enabled && (!saving || LocalTelevision.current),
        onClick = {
            if (!saving) {
                if (status == Explicit.DETECTED) confirming = true else save()
            }
        },
    ) {
        Icon(
            Icons.Filled.Explicit,
            contentDescription = label,
            tint = when (status) {
                Explicit.CLEAN -> allowedTint
                Explicit.DETECTED, Explicit.MANUAL -> explicitTint
                Explicit.UNMARKED -> tint.copy(alpha = 0.55f)
            },
        )
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(label) },
            text = { Text("Allow “$title” on all guarded players? This overrides automatic flags for this recording, including metadata, title, version and lyrics.") },
            confirmButton = {
                TextButton(modifier = Modifier.tvFocus(), onClick = { confirming = false; save() }) { Text("Mark as clean") }
            },
            dismissButton = { TextButton(modifier = Modifier.tvFocus(), onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun TrackRatingButton(track: Track, rating: Rating?) {
    val session = LocalFamily.current ?: return
    val recording = track.recording() ?: return
    if (rating == null || rating.status != track.effectiveRating(rating) || !session.canEditTrack) return
    val busy by session.busy.collectAsStateWithLifecycle()
    key(session, recording, rating) {
        RatingButton(rating.status, track.displayName, recording !in busy, MaterialTheme.colorScheme.onSurface, 44.dp) {
            session.edit(recording, rating)
        }
    }
}

@Composable
internal fun FamilyControls(
    player: PlayerData,
    tint: Color,
    size: Dp = 44.dp,
    tvTransportFocus: FocusRequester? = null,
) {
    val session = LocalFamily.current
    val queue = player.queueInfo
    val status = player.playingRating.takeIf { session?.capabilities?.editPlaying == true }
    val item = queue?.activeItemId
    val available = session?.canControl == true && queue?.available == true
    val canRate = available && status != null && (status.clean == null || session?.canEdit == true)
    var ratingFocused by remember { mutableStateOf(false) }
    if (tvTransportFocus != null && ratingFocused && !canRate) {
        // Queue and player pushes can temporarily disagree, removing the focused button.
        SideEffect {
            ratingFocused = false
            tvTransportFocus.requestFocus()
        }
    }
    if (session == null || queue == null || player.externalSource != null) return
    val busy by session.busy.collectAsStateWithLifecycle()
    val saving = queue.id in busy
    if (status != null && item != null) {
        RatingButton(
            status, queue.currentItem?.track?.displayName.orEmpty(), canRate, tint, size,
            modifier = if (tvTransportFocus == null) Modifier else Modifier.onFocusChanged {
                ratingFocused = it.isFocused
            },
            saving = saving,
            // Reset any confirmation for the old recording without replacing the focus target.
            confirmationKey = remember(session, queue.id, item) { Any() },
        ) { session.editPlaying(queue.id, item, status) }
    }
    if (!session.capabilities.guard) return
    val focus = rememberTvFocus()
    val accent = MaterialTheme.colorScheme.primary
    val label = if (queue.familyMode) "Family Guard on, turn off" else "Family Guard off, turn on"
    val faceTint = if (queue.familyMode) allowedTint else tint
    IconButton(
        modifier = Modifier.size(size).then(focus?.modifier ?: Modifier)
            .then(if (focus?.focused == true) Modifier.background(accent, RoundedCornerShape(8.dp)) else Modifier),
        enabled = available && (!saving || focus != null),
        onClick = { if (!saving) session.guard(queue.id, !queue.familyMode) },
    ) {
        if (focus != null) {
            TvGuardIcon(queue.familyMode, label, if (focus.focused) accent.tvInk() else faceTint)
        } else {
            Icon(
                if (queue.familyMode) Icons.Outlined.ChildCare else Icons.Outlined.NoAccounts,
                contentDescription = label,
                tint = faceTint,
            )
        }
    }
}

@Composable
private fun TvGuardIcon(on: Boolean, label: String, tint: Color) {
    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
        // Clear a narrow gap in just the face so the slash reads over artwork and focus.
        val slash = if (on) Modifier else Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val inset = 3.dp.toPx()
                val start = Offset(inset, inset)
                val end = Offset(size.width - inset, size.height - inset)
                drawLine(Color.Transparent, start, end, 5.dp.toPx(), StrokeCap.Round, blendMode = BlendMode.Clear)
                drawLine(tint, start, end, 2.5.dp.toPx(), StrokeCap.Round)
            }
        Icon(Icons.Outlined.ChildCare, contentDescription = label, modifier = Modifier.size(24.dp).then(slash), tint = tint)
        if (on) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.align(Alignment.BottomEnd).size(16.dp)
                    .background(allowedTint, CircleShape).border(1.dp, Color.Black, CircleShape),
                tint = Color.Black,
            )
        }
    }
}
