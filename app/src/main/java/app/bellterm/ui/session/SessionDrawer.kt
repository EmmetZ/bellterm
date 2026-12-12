package app.bellterm.ui.session

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.bellterm.R
import app.bellterm.core.Agent
import app.bellterm.core.AgentStatus
import app.bellterm.core.Connection
import app.bellterm.core.Machine
import app.bellterm.core.ShellView
import app.bellterm.core.Workspace
import app.bellterm.data.Node
import app.bellterm.ui.components.NodeAvatar
import app.bellterm.ui.glass.GlassMenu
import app.bellterm.ui.glass.AppMenuItem
import app.bellterm.ui.theme.color

/**
 * Herdr's sidebar as a navigation drawer: every workspace with its branch and
 * the daemon's status dot, and every agent. A long press on a workspace
 * offers renaming or closing it. Tabs are switched from the session's own tab
 * row. The header switches between saved nodes and Herdr machines.
 */
@Composable
fun SessionDrawer(
    node: Node,
    view: ShellView?,
    state: Connection.State,
    onWorkspace: (Workspace) -> Unit,
    onAgent: (Agent) -> Unit,
    onNewWorkspace: () -> Unit,
    onRenameWorkspace: (Workspace) -> Unit,
    onCloseWorkspace: (Workspace) -> Unit,
    hosts: List<Node>,
    onHost: (Node) -> Unit,
    machines: List<Machine>,
    onMachine: (Machine) -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalDrawerSheet(
        drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        drawerTonalElevation = 0.dp,
        modifier = modifier.testTag("session:drawer_sheet"),
    ) {
        var expanded by remember(node.id) { mutableStateOf(false) }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .testTag("session:host_picker")
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.switch_host)) { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NodeAvatar(node.title, node.color, size = 32.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(node.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        hostDetail(node.destination, node.session),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val connectionLabel = when (state) {
                        is Connection.State.Connected -> stringResource(R.string.attached_summary, view?.workspaces?.size ?: 0, view?.agents?.size ?: 0)
                        is Connection.State.Connecting -> stringResource(R.string.connecting)
                        is Connection.State.SettingUp -> stringResource(R.string.herdr_setup_pill)
                        else -> stringResource(R.string.disconnected)
                    }
                    Text(
                        connectionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = state.color(),
                    )
                }
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GlassMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                // Include the menu's shadow inside the drawer on both sides.
                offset = DpOffset(16.dp, 4.dp),
                modifier = Modifier.width(maxWidth - 32.dp).heightIn(max = maxHeight * 0.65f)
                    .testTag("session:host_list")
                    .semantics { testTagsAsResourceId = true },
            ) {
                hosts.forEach { host ->
                    val current = host.id == node.id
                    HostRow(host.title, host.destination, host.session, host.color, current) {
                        expanded = false
                        if (!current) onHost(host)
                    }
                }
                if (machines.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.machines))
                    machines.forEach { machine ->
                        HostRow(machine.label, machine.target, machine.session, node.color, current = false) {
                            expanded = false
                            onMachine(machine)
                        }
                    }
                }
            }
        }
        LazyColumn(Modifier.padding(horizontal = 8.dp)) {
            item { SectionLabel(stringResource(R.string.workspaces)) }
            items(view?.workspaces.orEmpty(), key = { "w" + it.id }) { workspace ->
                val status = workspace.status.label()
                DrawerRow(
                    selected = workspace.focused,
                    onClick = { onWorkspace(workspace) },
                    leading = { background -> DrawerStatusDot(workspace.status, background) },
                    title = workspace.label,
                    detail = workspaceDetail(workspace),
                    badge = workspace.number.toString(),
                    modifier = Modifier.testTag("workspace:${workspace.label}")
                        .semantics { status?.let { stateDescription = it } },
                    menu = { close ->
                        AppMenuItem(stringResource(R.string.rename_workspace), Icons.Default.Edit, onClick = { close(); onRenameWorkspace(workspace) })
                        AppMenuItem(
                            stringResource(R.string.close_workspace),
                            Icons.Default.Delete,
                            onClick = { close(); onCloseWorkspace(workspace) },
                            destructive = true,
                        )
                    },
                )
            }
            item {
                DrawerRow(
                    selected = false,
                    onClick = onNewWorkspace,
                    leading = { Icon(Icons.Default.Add, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary) },
                    title = stringResource(R.string.new_workspace),
                    detail = null,
                )
            }
            val agents = view?.agents.orEmpty()
            if (agents.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.agents)) }
                items(agents, key = { "a" + it.pane }) { agent ->
                    val workspace = view?.workspaces?.firstOrNull { it.id == agent.workspace }
                    DrawerRow(
                        selected = agent.focused,
                        onClick = { onAgent(agent) },
                        leading = { background -> DrawerStatusDot(agent.status, background) },
                        title = agent.displayName,
                        detail = listOfNotNull(agent.status.label(), workspace?.label, agent.title).joinToString(" · "),
                        detailLines = 2,
                    )
                }
            }
            item { Spacer(Modifier.size(8.dp)) }
        }
    }
}

private fun hostDetail(target: String, session: String) =
    if (session == "default") target else "$target · $session"

@Composable
private fun HostRow(label: String, target: String, session: String, color: Int, current: Boolean, onClick: () -> Unit) {
    DrawerRow(
        selected = current,
        onClick = onClick,
        leading = { NodeAvatar(label, color, size = 24.dp) },
        title = label,
        detail = hostDetail(target, session),
        modifier = Modifier.testTag("machine:$label"),
    )
}

@Composable
private fun DrawerRow(
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable (background: Color) -> Unit,
    title: String,
    detail: String?,
    detailLines: Int = 1,
    badge: String? = null,
    modifier: Modifier = Modifier,
    /** Actions a long press offers; they receive a callback that closes the menu. */
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) colors.primaryContainer else Color.Transparent, label = "row")
    val textColor = if (selected) colors.onPrimaryContainer else colors.onSurface
    val haptics = LocalHapticFeedback.current
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .semantics { this.selected = selected }
                .background(fill)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = menu?.let {
                        {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            open = true
                        }
                    },
                    onLongClickLabel = menu?.let { stringResource(R.string.more) },
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leading(fill.compositeOver(colors.surfaceContainerHigh))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                detail?.takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = if (selected) textColor else colors.onSurfaceVariant, maxLines = detailLines, overflow = TextOverflow.Ellipsis)
                }
            }
            badge?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) textColor else colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        menu?.let { items ->
            GlassMenu(expanded = open, onDismissRequest = { open = false }, offset = DpOffset(12.dp, 0.dp)) { items { open = false } }
        }
    }
}

private fun workspaceDetail(workspace: Workspace): String? {
    val parts = mutableListOf<String>()
    workspace.branch?.let { parts += it }
    val ahead = workspace.ahead ?: 0
    val behind = workspace.behind ?: 0
    if (ahead > 0) parts += "↑$ahead"
    if (behind > 0) parts += "↓$behind"
    if (workspace.linkedWorktree) workspace.worktree?.let { parts += "⎇ $it" }
    return parts.takeIf { it.isNotEmpty() }?.joinToString("  ")
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun DrawerStatusDot(status: AgentStatus, background: Color) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        AgentStatusDot(status, background, Modifier.size(10.dp))
    }
}
