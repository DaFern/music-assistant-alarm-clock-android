package io.music_assistant.client.ui.utils

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.unit.dp

// At the crossover between the black and white WCAG contrast ratios.
fun Color.tvInk() = if (luminance() > 0.179f) Color.Black else Color.White

/** The last actual leaf, rather than a whole list or its first visible row. */
class TvReturnTarget {
    internal var last: FocusRequester? = null
    fun restore(): Boolean = last?.requestFocus() == true
}

val LocalTvReturnTarget = compositionLocalOf<TvReturnTarget?> { null }

class TvFocusState internal constructor(private val target: TvReturnTarget?) {
    private val requester = FocusRequester()
    var focused by mutableStateOf(false)
        private set
    val modifier = Modifier.focusRequester(requester).onFocusChanged {
        focused = it.isFocused
        if (it.isFocused) target?.last = requester
    }

    internal fun detach() {
        if (target?.last === requester) target.last = null
    }
}

@Composable
fun rememberTvFocus(): TvFocusState? {
    if (!LocalTelevision.current) return null
    val target = LocalTvReturnTarget.current
    val state = remember(target) { TvFocusState(target) }
    if (target != null) DisposableEffect(state) { onDispose { state.detach() } }
    return state
}

/** For transparent controls. Recolour glyphs together, including icons with explicit tints.
 * Rows with artwork or stateful children supply their own foreground via rememberTvFocus. */
fun Modifier.tvFocus(tint: Boolean = true): Modifier = composed {
    val focus = rememberTvFocus() ?: return@composed this
    val base = then(focus.modifier)
    if (!focus.focused) return@composed base
    val accent = MaterialTheme.colorScheme.primary
    val filled = base.background(accent, RoundedCornerShape(8.dp))
    if (!tint) return@composed filled
    filled.drawWithCache {
        val paint = Paint().apply { colorFilter = ColorFilter.tint(accent.tvInk()) }
        val bounds = Rect(0f, 0f, size.width, size.height)
        onDrawWithContent {
            drawContext.canvas.withSaveLayer(bounds, paint) { this@onDrawWithContent.drawContent() }
        }
    }
}
