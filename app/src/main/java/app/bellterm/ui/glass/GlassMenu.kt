package app.bellterm.ui.glass

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

private val MenuShadowPadding = 24.dp

/** An opaque rounded menu whose shadow and content share the entire enter/exit animation. */
@Composable
fun GlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    if (!state.currentState && !state.targetState) return

    var origin by remember { mutableStateOf(TransformOrigin.Center) }
    val density = LocalDensity.current
    val positionProvider = remember(offset, density) {
        with(density) {
            GlassMenuPositionProvider(
                offset = IntOffset(offset.x.roundToPx(), offset.y.roundToPx()),
                shadowPadding = MenuShadowPadding.roundToPx(),
                verticalMargin = 48.dp.roundToPx(),
                onPositioned = { origin = it },
            )
        }
    }
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        val transition = rememberTransition(state, label = "glass-menu")
        val progress by transition.animateFloat(
            transitionSpec = { tween(durationMillis = if (targetState) 150 else 100) },
            label = "appearance",
        ) { visible -> if (visible) 1f else 0f }

        GlassMenuSurface(
            progress = { progress },
            transformOrigin = { origin },
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            content = content,
        )
    }
}

@Composable
internal fun GlassMenuSurface(
    progress: () -> Float,
    transformOrigin: () -> TransformOrigin,
    onDismissRequest: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier
            .graphicsLayer {
                val fraction = progress()
                alpha = fraction
                scaleX = 0.8f + 0.2f * fraction
                scaleY = scaleX
                this.transformOrigin = transformOrigin()
            }
            // Alpha < 1 creates an offscreen layer. Include the shadow in its
            // measured bounds so fading does not clip it to the menu rectangle.
            .pointerInput(onDismissRequest) { detectTapGestures { onDismissRequest() } }
            .padding(MenuShadowPadding),
    ) {
        Surface(
            modifier = Modifier.pointerInput(Unit) { detectTapGestures {} },
            shape = MenuShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp,
            // Stay within Compose Popup's supported window elevation.
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .width(IntrinsicSize.Max)
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
        }
    }
}

/** Position the visible menu at its anchor while keeping its shadow padding on screen. */
internal class GlassMenuPositionProvider(
    private val offset: IntOffset,
    private val shadowPadding: Int,
    private val verticalMargin: Int,
    private val onPositioned: (TransformOrigin) -> Unit = {},
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val padding = shadowPadding
        val menuWidth = (popupContentSize.width - 2 * padding).coerceAtLeast(0)
        val menuHeight = (popupContentSize.height - 2 * padding).coerceAtLeast(0)
        val maxX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val dx = if (layoutDirection == LayoutDirection.Ltr) offset.x else -offset.x
        val left = anchorBounds.left + dx - padding
        val right = anchorBounds.right + dx - menuWidth - padding
        val candidates = if (layoutDirection == LayoutDirection.Ltr) listOf(left, right) else listOf(right, left)
        val x = candidates.firstOrNull { it in 0..maxX } ?: candidates.first().coerceIn(0, maxX)

        val margin = (verticalMargin - padding).coerceIn(0, maxY / 2)
        val below = anchorBounds.bottom + offset.y - padding
        val above = anchorBounds.top - offset.y - menuHeight - padding
        val y = listOf(below, above).firstOrNull { it in margin..(maxY - margin) }
            ?: below.coerceIn(margin, maxY - margin)

        // Scale from the anchor's intersection with the visible surface, not
        // from the padded window edge: padding must not make the menu drift.
        fun pivot(anchorStart: Int, anchorEnd: Int, menuStart: Int, menuLength: Int, popupLength: Int): Float {
            if (popupLength == 0) return 0.5f
            val menuEnd = menuStart + menuLength
            val point = when {
                menuStart >= anchorEnd -> menuStart
                menuEnd <= anchorStart -> menuEnd
                else -> (maxOf(anchorStart, menuStart) + minOf(anchorEnd, menuEnd)) / 2
            }
            return (padding + point - menuStart).toFloat() / popupLength
        }
        onPositioned(
            TransformOrigin(
                pivot(anchorBounds.left, anchorBounds.right, x + padding, menuWidth, popupContentSize.width),
                pivot(anchorBounds.top, anchorBounds.bottom, y + padding, menuHeight, popupContentSize.height),
            ),
        )
        return IntOffset(x, y)
    }
}
