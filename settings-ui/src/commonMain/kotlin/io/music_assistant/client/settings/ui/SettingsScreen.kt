package io.music_assistant.client.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import io.music_assistant.client.ui.utils.LocalTelevision
import androidx.compose.ui.unit.dp
import io.music_assistant.client.ui.utils.clearFocusOnScroll

@Composable
fun SettingsScreen(
    contentPadding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) {
    val first = remember { FocusRequester() }
    val tv = LocalTelevision.current
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .then(if (tv) Modifier.padding(contentPadding).focusRequester(first) else Modifier)
                .clearFocusOnScroll() // Close keyboard when scrolling
                .verticalScroll(rememberScrollState())
                .then(if (tv) Modifier else Modifier.padding(contentPadding)),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
    }
    if (tv) LaunchedEffect(Unit) { first.requestFocus() }
}
