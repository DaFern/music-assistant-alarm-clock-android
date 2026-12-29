package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.music_assistant.client.ui.utils.rememberTvFocus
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
