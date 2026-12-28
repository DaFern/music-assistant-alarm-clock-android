package io.music_assistant.client.ui.compose

import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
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
        // Fallback for browsing and sign-in. Reject containers before drawing; transport
        // buttons also paint their own focus state independently of Android's view bounds.
        val view = LocalView.current
        var target by remember(view) { mutableStateOf<Rect?>(null) }
        DisposableEffect(view) {
            val observer = view.viewTreeObserver
            val rect = Rect()
            val listener = ViewTreeObserver.OnPreDrawListener {
                view.getFocusedRect(rect)
                if (!view.hasWindowFocus() || !view.isFocused || rect.isEmpty) {
                    target = null
                } else if (rect != target) {
                    target = Rect(rect)
                }
                true
            }
            observer.addOnPreDrawListener(listener)
            onDispose { if (observer.isAlive) observer.removeOnPreDrawListener(listener) }
        }
        Box(
            Modifier.fillMaxSize()
                .drawWithContent {
                    drawContent()
                    val rect = target ?: return@drawWithContent
                    val tile = rect.width() <= 210.dp.toPx() && rect.height() <= 240.dp.toPx()
                    if (!tile && (rect.height() > 88.dp.toPx() || rect.width() >= size.width)) return@drawWithContent
                    val origin = Offset(rect.left.toFloat(), rect.top.toFloat())
                    val extent = Size(rect.width().toFloat(), rect.height().toFloat())
                    val radius = CornerRadius(10.dp.toPx())
                    drawRoundRect(Color.Black, origin, extent, radius, style = Stroke(4.dp.toPx()))
                    drawRoundRect(Color.White, origin, extent, radius, style = Stroke(2.dp.toPx()))
                },
        ) {
            App()
        }
    }
}
