package io.music_assistant.client.ui.compose.home.players

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.music_assistant.client.data.model.client.PlayerData
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.rememberTvFocus
import io.music_assistant.client.ui.utils.tvInk
import musicassistantclient.composeapp.generated.resources.Res
import musicassistantclient.composeapp.generated.resources.group
import musicassistantclient.composeapp.generated.resources.players_group_settings
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

private val ContainerSize = 40.dp

/**
 * The button that opens the group settings of [player], with the group count from [groupBadge].
 *
 * Not an `IconButton`: it clips its content to its 40 dp circle, which cuts a "+N" badge.
 */
@Composable
fun GroupButton(
    player: PlayerData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val focus = rememberTvFocus()
    val active = focus?.focused == true
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(ContainerSize).widthIn(min = ContainerSize)
            .then(focus?.modifier ?: Modifier)
            .then(if (active) Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier)
            .clickable(
                onClick = onClick,
                role = Role.Button,
                interactionSource = null,
                indication = ripple(bounded = false, radius = ContainerSize / 2),
            ),
        contentAlignment = Alignment.Center,
    ) {
        GroupIconWithCount(player = player, tint = tint, focused = active)
    }
}

/** Keep the TV count within the button outline, including for multi-digit groups. */
@Composable
fun GroupIconWithCount(
    player: PlayerData,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    focused: Boolean = false,
) {
    val count = player.groupBadge()
    val icon: @Composable () -> Unit = {
        Icon(
            vectorResource(Res.drawable.group),
            contentDescription = stringResource(Res.string.players_group_settings),
            modifier = modifier,
            tint = if (focused) MaterialTheme.colorScheme.primary.tvInk() else tint,
        )
    }
    if (LocalTelevision.current && count != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            icon()
            GroupCountBadge(count, focused = focused)
        }
    } else {
        BadgedBox(badge = { count?.let { GroupCountBadge(it) } }) { icon() }
    }
}
