package app.bellterm.ui.session

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.bellterm.R
import app.bellterm.core.Connection
import app.bellterm.core.Tab
import app.bellterm.ui.glass.GlassMenu
import app.bellterm.ui.glass.AppMenuItem
import app.bellterm.ui.glass.ToolbarAction
import app.bellterm.ui.theme.color

/** A compact session strip with larger hit areas around its smaller controls. */
@Composable
internal fun SessionToolbar(
    title: String,
    state: Connection.State,
    tabs: List<Tab>,
    selectedId: String?,
    onDrawer: () -> Unit,
    onTab: (String) -> Unit,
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
            ToolbarAction(
                Icons.Default.Menu,
                "${stringResource(R.string.workspaces)} · $title",
                onClick = onDrawer,
                modifier = Modifier.testTag("session:drawer"),
                size = 40.dp,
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
                onTab = onTab,
                onRename = onRename,
                onClose = onClose,
                modifier = Modifier.weight(1f),
            )
        }
        actions()
    }
}

/** A dot for the connection: green attached, pulsing blue while connecting, red otherwise. */
@Composable
private fun ConnectionDot(state: Connection.State) {
    val color = state.color()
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
 * The focused workspace's tabs, with a tonal highlight on the selected tab.
 * A long press offers renaming or closing that tab.
 */
@Composable
private fun TabStrip(
    tabs: List<Tab>,
    selectedId: String?,
    onTab: (String) -> Unit,
    onRename: (Tab) -> Unit,
    onClose: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val selected = tabs.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    LaunchedEffect(selected, tabs.size) { list.animateScrollToItem(selected) }
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier) {
        val tabWidth = minOf(144.dp, (maxWidth - 4.dp).coerceAtLeast(1.dp))
        LazyRow(
            state = list,
            modifier = Modifier.fillMaxWidth().height(40.dp)
                .padding(horizontal = 2.dp).testTag("session:tabs"),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(tabs, key = { _, t -> t.id }) { _, t ->
                val chosen = t.id == selectedId
                val status = t.status.label()
                val fill by animateColorAsState(if (chosen) colors.primaryContainer else Color.Transparent, label = "tab")
                val text by animateColorAsState(if (chosen) colors.onPrimaryContainer else colors.onSurfaceVariant, label = "tabText")
                var menu by remember { mutableStateOf(false) }
                Box(
                    Modifier.height(40.dp)
                        .widthIn(min = minOf(48.dp, tabWidth), max = tabWidth)
                        .clip(RoundedCornerShape(8.dp))
                        .semantics {
                            this.selected = chosen
                            status?.let { stateDescription = it }
                        }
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
                        AgentStatusDot(t.status, fill.compositeOver(colors.surface), Modifier.size(8.dp))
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
                        AppMenuItem(stringResource(R.string.rename_tab), Icons.Default.Edit, onClick = { menu = false; onRename(t) })
                        AppMenuItem(stringResource(R.string.close_tab), Icons.Default.Close, onClick = { menu = false; onClose(t) }, destructive = true)
                    }
                }
            }
        }
    }
}
