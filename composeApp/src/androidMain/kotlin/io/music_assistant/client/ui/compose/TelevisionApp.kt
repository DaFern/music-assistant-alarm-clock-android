package io.music_assistant.client.ui.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.music_assistant.client.ui.utils.LocalTelevision

@Composable
fun TelevisionApp() {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalTelevision provides true,
        LocalDensity provides Density(density.density * 1.12f, density.fontScale * 1.08f),
    ) {
        App()
    }
}
