package io.music_assistant.client.ui.compose.home.players

import androidx.compose.material3.Badge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.music_assistant.client.ui.utils.tvInk

/** The count badge of a player group, in the primary color. */
@Composable
fun GroupCountBadge(count: String, modifier: Modifier = Modifier, focused: Boolean = false) {
    val primary = MaterialTheme.colorScheme.primary
    Badge(
        modifier = modifier,
        containerColor = if (focused) primary.tvInk() else primary,
        contentColor = if (focused) primary else MaterialTheme.colorScheme.onPrimary,
    ) {
        Text(count)
    }
}
