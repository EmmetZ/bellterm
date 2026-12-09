package app.bellterm.ui.session

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.bellterm.R
import app.bellterm.core.AgentStatus
import app.bellterm.core.Connection
import app.bellterm.core.Tab
import app.bellterm.ui.glass.GlassMenu
import app.bellterm.ui.glass.GlassMenuItem
import app.bellterm.ui.glass.pressScale
import app.bellterm.ui.theme.color

/** A compact session strip with larger hit areas around its smaller controls. */
@Composable
internal fun SessionToolbar(
    title: String,
    state: Connection.State,
    tabs: List<Tab>,
    selectedId: String?,
    accent: Color,
    dark: Boolean,
    onDrawer: () -> Unit,
    onTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onRename: (Tab) -> Unit,
    onClose: (Tab) -> Unit,
    actions: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 2.dp)
            .testTag("session:title").semantics { contentDescription = title },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            SessionIconButton(
                Icons.Default.Menu,
                "${stringResource(R.string.workspaces)} · $title",
                onClick = onDrawer,
                modifier = Modifier.testTag("session:drawer"),
            )
            Box(Modifier.align(Alignment.TopEnd).padding(2.dp)) { ConnectionDot(state) }
        }
        if (tabs.isEmpty()) {
            Text(
                title,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            TabStrip(
                tabs = tabs,
                selectedId = selectedId,
                accent = accent,
                dark = dark,
                onTab = onTab,
                onNewTab = onNewTab,
                onRename = onRename,
                onClose = onClose,
                modifier = Modifier.weight(1f),
            )
        }
        actions()
    }
}

/** Flat, compact controls retain a 40 dp hit area around their 32 dp face. */
@Composable
internal fun SessionIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier.size(40.dp).pressScale(interaction, 0.92f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** A dot for the connection: green attached, pulsing blue while connecting, red otherwise. */
@Composable
private fun ConnectionDot(state: Connection.State) {
    val color = when (state) {
        is Connection.State.Connected -> AgentStatus.Done.color()
        is Connection.State.Connecting, is Connection.State.SettingUp -> AgentStatus.Working.color()
        else -> MaterialTheme.colorScheme.error
    }
    val pulse = if (state is Connection.State.Connecting || state is Connection.State.SettingUp) {
        rememberInfiniteTransition(label = "pulse").animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "alpha",
        ).value
    } else {
        1f
    }
    Box(
        Modifier
            .size(6.dp)
            .graphicsLayer { alpha = pulse }
            .clip(CircleShape)
            .background(color)
            .testTag("session:state:" + state::class.simpleName),
    )
}

/**
 * The focused workspace's tabs as compact rounded rectangles; the chosen one wears
 * the node's colour. A long press offers renaming or closing that tab.
 */
@Composable
private fun TabStrip(
    tabs: List<Tab>,
    selectedId: String?,
    accent: Color,
    dark: Boolean,
    onTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onRename: (Tab) -> Unit,
    onClose: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val selected = tabs.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    LaunchedEffect(selected, tabs.size) { list.animateScrollToItem(selected) }
    val accentText = if (dark) lerp(accent, Color.White, 0.35f) else lerp(accent, Color.Black, 0.2f)
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val tabWidth = minOf(144.dp, (maxWidth - 4.dp).coerceAtLeast(1.dp))
            LazyRow(
                state = list,
                modifier = Modifier.fillMaxWidth().height(40.dp)
                    .padding(horizontal = 2.dp).testTag("session:tabs"),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(tabs, key = { _, t -> t.id }) { _, t ->
                    val chosen = t.id == selectedId
                    val fill by animateColorAsState(if (chosen) accent.copy(alpha = if (dark) 0.22f else 0.12f) else Color.Transparent, label = "tab")
                    val text by animateColorAsState(if (chosen) accentText else MaterialTheme.colorScheme.onSurfaceVariant, label = "tabText")
                    var menu by remember { mutableStateOf(false) }
                    Box(
                        Modifier.height(40.dp)
                            .widthIn(min = minOf(48.dp, tabWidth), max = tabWidth)
                            .clip(RoundedCornerShape(8.dp))
                            .semantics { this.selected = chosen }
                            .combinedClickable(
                                role = Role.Tab,
                                onClick = { onTab(t.id) },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menu = true
                                },
                                onLongClickLabel = stringResource(R.string.more),
                            )
                            .testTag("tab:${t.label}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier.height(32.dp)
                                .widthIn(min = minOf(48.dp, tabWidth), max = tabWidth)
                                .clip(RoundedCornerShape(8.dp)).background(fill)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        ) {
                            if (t.status != AgentStatus.Unknown) {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(t.status.color()))
                            }
                            Text(
                                t.label,
                                color = text,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        GlassMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            GlassMenuItem(stringResource(R.string.rename_tab), Icons.Default.Edit, onClick = { menu = false; onRename(t) })
                            GlassMenuItem(stringResource(R.string.close_tab), Icons.Default.Close, onClick = { menu = false; onClose(t) }, destructive = true)
                        }
                    }
                }
            }
        }
        SessionIconButton(Icons.Default.Add, stringResource(R.string.new_tab), onClick = onNewTab, modifier = Modifier.testTag("session:new_tab"))
    }
}
