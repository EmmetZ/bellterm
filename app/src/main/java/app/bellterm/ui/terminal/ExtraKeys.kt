package app.bellterm.ui.terminal

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bellterm.R
import app.bellterm.data.ExtraKeyId
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What one extra key does. */
sealed interface ExtraKey {
    val id: ExtraKeyId
    val label: String

    data class Key(override val id: ExtraKeyId, override val label: String, val keyCode: Int, val repeats: Boolean = false) : ExtraKey
    data class Text(override val id: ExtraKeyId, override val label: String, val text: String) : ExtraKey
    data class Modifier(override val id: ExtraKeyId, override val label: String, val meta: Int) : ExtraKey
}

private val extraKeysById: Map<ExtraKeyId, ExtraKey> = listOf(
    ExtraKey.Key(ExtraKeyId.Escape, "Esc", KeyEvent.KEYCODE_ESCAPE),
    ExtraKey.Key(ExtraKeyId.Tab, "Tab", KeyEvent.KEYCODE_TAB),
    ExtraKey.Modifier(ExtraKeyId.Ctrl, "Ctrl", KeyEvent.META_CTRL_ON),
    ExtraKey.Modifier(ExtraKeyId.Alt, "Alt", KeyEvent.META_ALT_ON),
    ExtraKey.Modifier(ExtraKeyId.Shift, "Shift", KeyEvent.META_SHIFT_ON),
    ExtraKey.Key(ExtraKeyId.Left, "←", KeyEvent.KEYCODE_DPAD_LEFT, repeats = true),
    ExtraKey.Key(ExtraKeyId.Up, "↑", KeyEvent.KEYCODE_DPAD_UP, repeats = true),
    ExtraKey.Key(ExtraKeyId.Down, "↓", KeyEvent.KEYCODE_DPAD_DOWN, repeats = true),
    ExtraKey.Key(ExtraKeyId.Right, "→", KeyEvent.KEYCODE_DPAD_RIGHT, repeats = true),
    ExtraKey.Text(ExtraKeyId.Pipe, "|", "|"),
    ExtraKey.Text(ExtraKeyId.Slash, "/", "/"),
    ExtraKey.Text(ExtraKeyId.Minus, "-", "-"),
    ExtraKey.Text(ExtraKeyId.Tilde, "~", "~"),
    ExtraKey.Key(ExtraKeyId.Home, "Home", KeyEvent.KEYCODE_MOVE_HOME),
    ExtraKey.Key(ExtraKeyId.End, "End", KeyEvent.KEYCODE_MOVE_END),
    ExtraKey.Key(ExtraKeyId.PageUp, "PgUp", KeyEvent.KEYCODE_PAGE_UP, repeats = true),
    ExtraKey.Key(ExtraKeyId.PageDown, "PgDn", KeyEvent.KEYCODE_PAGE_DOWN, repeats = true),
).associateBy { it.id }

fun extraKey(id: ExtraKeyId): ExtraKey = extraKeysById.getValue(id)

/**
 * The row of keys a phone keyboard lacks. Shift, Ctrl and Alt latch for the next key
 * or character, as on Termux; arrows and paging keys repeat while held. Keys
 * use the session palette for latched modifiers.
 */
@Composable
fun ExtraKeysRow(
    keys: List<ExtraKey>,
    keyboardVisible: Boolean,
    onToggleKeyboard: () -> Unit,
    latched: Int,
    onLatch: (Int) -> Unit,
    onKey: (keyCode: Int, metaState: Int, repeat: Boolean) -> Unit,
    onText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnKey by rememberUpdatedState(onKey)
    val currentOnText by rememberUpdatedState(onText)
    val currentOnLatch by rememberUpdatedState(onLatch)
    val currentLatched by rememberUpdatedState(latched)
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .drawBehind { drawRect(colors.outlineVariant, size = size.copy(height = 1.dp.toPx())) }
            .then(modifier)
            .testTag("extra_keys"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).wrapContentWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (extra in keys) key(extra.id) {
                val key = extra
                val active = key is ExtraKey.Modifier && latched and key.meta != 0
                var down by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(if (down) 0.88f else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "key")
                val fill by animateColorAsState(
                    when {
                        active -> colors.primaryContainer
                        down -> colors.surfaceContainerHighest
                        else -> Color.Transparent
                    },
                    label = "keyFill",
                )
                val base = Modifier
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .heightIn(min = 36.dp)
                    .widthIn(min = 38.dp)
                    .clip(KeyShape)
                    .background(fill)
                    .testTag("key:${key.label}")
                val gesture = when (key) {
                    is ExtraKey.Key -> if (key.repeats) {
                        base.pointerInput(key) {
                            coroutineScope {
                                val repeatScope = this
                                awaitEachGesture {
                                    awaitFirstDown()
                                    down = true
                                    // A held arrow keeps its chord even after the latch is consumed.
                                    val meta = currentLatched
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnKey(key.keyCode, meta, false)
                                    val repeat = repeatScope.launch {
                                        delay(400)
                                        while (true) {
                                            currentOnKey(key.keyCode, meta, true)
                                            delay(60)
                                        }
                                    }
                                    try {
                                        waitForUpOrCancellation()
                                    } finally {
                                        repeat.cancel()
                                        down = false
                                    }
                                }
                            }
                        }
                    } else {
                        base.press({ down = it }) { currentOnKey(key.keyCode, currentLatched, false) }
                    }
                    is ExtraKey.Text -> base.press({ down = it }) { currentOnText(key.text) }
                    is ExtraKey.Modifier -> base.press({ down = it }) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnLatch(currentLatched xor key.meta)
                    }
                }
                Box(gesture.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        key.label,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp,
                        color = if (active) colors.onPrimaryContainer else colors.onSurface,
                    )
                }
            }
        }
        VerticalDivider(Modifier.height(24.dp))
        Box(
            Modifier.widthIn(min = 48.dp).height(40.dp)
                .testTag("session:keyboard")
                .clickable(role = Role.Button, onClick = onToggleKeyboard),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (keyboardVisible) R.drawable.ic_keyboard_hide else R.drawable.ic_keyboard),
                stringResource(if (keyboardVisible) R.string.hide_keyboard else R.string.show_keyboard),
                tint = if (keyboardVisible) colors.primary else colors.onSurface,
            )
        }
    }
}

private val KeyShape = RoundedCornerShape(6.dp)

/** A tap that reports press state, for the cap's shrink, without a ripple. */
@Composable
private fun Modifier.press(onPressed: (Boolean) -> Unit, onTap: () -> Unit): Modifier {
    val currentOnPressed by rememberUpdatedState(onPressed)
    val currentOnTap by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        detectTapGestures(
            onPress = {
                currentOnPressed(true)
                try {
                    tryAwaitRelease()
                } finally {
                    currentOnPressed(false)
                }
            },
            onTap = { currentOnTap() },
        )
    }
}
