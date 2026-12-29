package io.music_assistant.client.ui.compose.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.LocalTvReturnTarget

/** Keep each touch sheet's original insets, drag behaviour and dismissal policy. */
@Composable
internal fun AdaptiveSheet(
    onDismiss: () -> Unit,
    fullScreen: Boolean = true,
    mobile: @Composable (@Composable ColumnScope.() -> Unit) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalTelevision.current) TvDialog(onDismiss, fullScreen, content = content) else mobile(content)
}

@Composable
internal fun TvDialog(
    onDismiss: () -> Unit,
    fullScreen: Boolean = false,
    focusFirst: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalTvReturnTarget provides null) {
            val first = remember { FocusRequester() }
            Surface(
                modifier = if (fullScreen) Modifier.fillMaxSize() else Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                shape = if (fullScreen) RectangleShape else RoundedCornerShape(20.dp),
            ) {
                Column(Modifier.padding(16.dp).focusRequester(first), content = content)
            }
            if (focusFirst) LaunchedEffect(Unit) { first.requestFocus() }
        }
    }
}
