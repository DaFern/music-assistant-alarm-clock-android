package io.music_assistant.client.ui.compose.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import io.music_assistant.client.ui.utils.LocalTelevision
import io.music_assistant.client.ui.utils.LocalTvReturnTarget
import io.music_assistant.client.ui.utils.TvReturnTarget
import io.music_assistant.client.ui.utils.rememberTvFocus
import io.music_assistant.client.ui.utils.tvInk

@Composable
fun FloatingBar(
    expanded: Boolean = false,
    onExpand: (Boolean) -> Unit = {},
    content: @Composable (expanded: Boolean, contentPadding: PaddingValues) -> Unit,
) {
    val tv = LocalTelevision.current
    val focus = if (!expanded) rememberTvFocus() else null
    val accent = MaterialTheme.colorScheme.primary
    val clip by animateDpAsState(if (expanded) 0.dp else 16.dp)
    val padding by animateDpAsState(if (expanded) 0.dp else 8.dp)
    val paddingValues = PaddingValues(padding)

    Surface(
        modifier = Modifier
            .testTag(FloatingBarSemantics.TAG)
            .padding(paddingValues)
            .fillMaxWidth()
            .let {
                if (expanded) {
                    it.fillMaxHeight()
                } else {
                    it.wrapContentHeight().then(focus?.modifier ?: Modifier)
                        .clickable(interactionSource = null, indication = null) { onExpand(true) }
                }
            },
        color = if (focus?.focused == true) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (focus?.focused == true) accent.tvInk()
            else if (tv) MaterialTheme.colorScheme.onSurface
            else androidx.compose.material3.contentColorFor(MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(clip),
    ) {
        Column {
            val contentPadding = if (expanded) {
                val windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom)
                windowInsets.asPaddingValues()
            } else {
                PaddingValues()
            }

            content(expanded, contentPadding)
        }
    }
}

@Composable
fun FloatingBarLayout(
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    floatingBar: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit = {},
) {
    val tv = LocalTelevision.current
    val returnTarget = remember { TvReturnTarget() }
    val browse = remember { FocusRequester() }
    val mini = if (tv && !expanded) Modifier.onPreviewKeyEvent {
        it.key == Key.DirectionUp && it.type == KeyEventType.KeyDown &&
            (returnTarget.restore() || browse.requestFocus())
    } else Modifier
    SubcomposeLayout(modifier = modifier.fillMaxSize()) { constraints ->
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)

        val floatingBarPlaceable =
            subcompose("floatingBar") { Box(modifier = mini.wrapContentHeight()) { floatingBar() } }
                .first()
                .measure(looseConstraints)

        val contentSubcompose = subcompose("content") {
            Box(modifier = Modifier.fillMaxSize()) {
                val floatingBarHeightDp = floatingBarPlaceable.height.toDp()
                if (tv) {
                    CompositionLocalProvider(LocalTvReturnTarget provides returnTarget) {
                        Box(Modifier.fillMaxSize().focusRequester(browse).focusGroup()) {
                            content(PaddingValues())
                        }
                    }
                } else {
                    content(PaddingValues(bottom = floatingBarHeightDp))
                    FloatingBarShadow(
                        modifier = Modifier.align(Alignment.BottomStart).height(floatingBarHeightDp),
                    )
                }
            }
        }
        val viewport = if (tv && !expanded) {
            looseConstraints.copy(maxHeight = (constraints.maxHeight - floatingBarPlaceable.height).coerceAtLeast(0))
        } else looseConstraints
        val contentPlaceable = contentSubcompose.first().measure(viewport)

        val layoutWidth = constraints.maxWidth
        val layoutHeight = constraints.maxHeight
        layout(layoutWidth, layoutHeight) {
            contentPlaceable.place(0, 0)
            floatingBarPlaceable.place(0, layoutHeight - floatingBarPlaceable.height)
        }
    }
}

@Composable
private fun FloatingBarShadow(modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.6f),
                    ),
                ),
            ),
    )
}

object FloatingBarSemantics {
    const val TAG = "FloatingBar"
}

@Preview
@Composable
private fun PreviewFloatingBarRow() {
    FloatingBarLayout(
        floatingBar = {
            FloatingBar { _, _ ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Left")
                    Text("Right")
                }
            }
        },
    )
}

@Preview
@Composable
private fun PreviewFloatingBarColumn() {
    FloatingBarLayout(
        floatingBar = {
            FloatingBar { _, _ ->
                Column {
                    Text("Top")
                    Text("Bottom")
                }
            }
        },
    )
}

@Preview
@Composable
private fun PreviewFloatingBarExpanded() {
    FloatingBarLayout(floatingBar = {
        FloatingBar(expanded = true) { _, _ ->
            Column {
                Text("Top")
                Text("Bottom")
            }
        }
    })
}
