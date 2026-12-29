package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.music_assistant.client.ui.utils.rememberTvFocus
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.tvInk

/** On TV the primary fill means remote focus, not the default action. */
@Composable
internal fun AccentButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    val focus = rememberTvFocus()
    val accent = MaterialTheme.colorScheme.primary
    Button(
        onClick = onClick,
        modifier = modifier.then(focus?.modifier ?: Modifier),
        enabled = enabled,
        colors = when {
            focus == null -> colors
            focus.focused -> ButtonDefaults.buttonColors(containerColor = accent, contentColor = accent.tvInk())
            else -> ButtonDefaults.filledTonalButtonColors()
        },
        content = content,
    )
}

@Composable
internal fun AccentFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val focus = rememberTvFocus()
    val accent = MaterialTheme.colorScheme.primary
    val ink = accent.tvInk()
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier.then(focus?.modifier ?: Modifier),
        trailingIcon = trailingIcon,
        colors = if (focus?.focused == true) FilterChipDefaults.filterChipColors(
            containerColor = accent, selectedContainerColor = accent,
            labelColor = ink, selectedLabelColor = ink,
            trailingIconColor = ink, selectedTrailingIconColor = ink,
        ) else FilterChipDefaults.filterChipColors(),
    )
}

@Composable
internal fun TextFieldColors.tvField(): TextFieldColors {
    if (!LocalTelevision.current) return this
    val accent = MaterialTheme.colorScheme.primary
    val ink = accent.tvInk()
    return copy(
        focusedContainerColor = accent, focusedTextColor = ink,
        focusedIndicatorColor = accent, focusedLabelColor = ink,
        focusedLeadingIconColor = ink, focusedTrailingIconColor = ink,
        focusedPlaceholderColor = ink, cursorColor = ink,
    )
}
