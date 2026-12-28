package io.music_assistant.client.ui.compose

import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.music_assistant.client.ui.utils.LocalTelevision

@Composable
fun TelevisionApp() {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalTelevision provides true,
        LocalDensity provides Density(density.density * 1.12f, density.fontScale * 1.08f),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { App() }
            RemoteFocusRing()
        }
    }
}

/** Follow the actual Compose focus target, including when a list scrolls under it. */
@Composable
private fun RemoteFocusRing() {
    val view = LocalView.current
    val bounds = remember(view) { mutableStateOf<Rect?>(null) }
    DisposableEffect(view) {
        val observer = view.viewTreeObserver
        val rect = Rect()
        val listener = ViewTreeObserver.OnPreDrawListener {
            view.getFocusedRect(rect)
            if (!view.hasWindowFocus() || !view.isFocused || rect.isEmpty ||
                (rect.width() >= view.width && rect.height() >= view.height)
            ) {
                bounds.value = null
            } else if (rect != bounds.value) {
                bounds.value = Rect(rect)
            }
            true
        }
        observer.addOnPreDrawListener(listener)
        onDispose { if (observer.isAlive) observer.removeOnPreDrawListener(listener) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val rect = bounds.value ?: return@Canvas
        val origin = Offset(rect.left.toFloat(), rect.top.toFloat())
        val extent = Size(rect.width().toFloat(), rect.height().toFloat())
        val radius = CornerRadius(10.dp.toPx())
        drawRoundRect(Color.Black, origin, extent, radius, style = Stroke(5.dp.toPx()))
        drawRoundRect(Color(0xFF67F7FF), origin, extent, radius, style = Stroke(3.dp.toPx()))
    }
}
