package app.bellterm.ui.session

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.bellterm.R
import app.bellterm.core.Agent
import app.bellterm.core.AgentStatus
import app.bellterm.core.Connection
import app.bellterm.core.ShellView
import app.bellterm.core.Workspace
import app.bellterm.data.Node
import app.bellterm.ui.components.NodeAvatar
import app.bellterm.ui.glass.GlassMenu
import app.bellterm.ui.glass.GlassMenuItem
import app.bellterm.ui.glass.menuColor
import app.bellterm.ui.theme.color

/**
 * Herdr's sidebar as a navigation drawer: every workspace with its branch and
 * the daemon's status dot, and every agent. A long press on a workspace
 * offers renaming or closing it. Tabs are switched from the session's own tab
 * row, not here. Like Herdr's own client, it also lists the host and the SSH
 * machines its Herdr saved, each a session of its own.
 */
@Composable
fun SessionDrawer(
    node: Node,
    view: ShellView?,
    state: Connection.State,
    accent: Color,
    onWorkspace: (Workspace) -> Unit,
    onAgent: (Agent) -> Unit,
    onNewWorkspace: () -> Unit,
    onRenameWorkspace: (Workspace) -> Unit,
    onCloseWorkspace: (Workspace) -> Unit,
    /** The host first, then its machines; empty when it saved none. */
    machines: List<MachineRow>,
    onMachine: (MachineRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalDrawerSheet(
        drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
        drawerContainerColor = menuColor(),
        drawerTonalElevation = 0.dp,
        modifier = modifier.testTag("session:drawer_sheet"),
    ) {
        LazyColumn(Modifier.padding(horizontal = 8.dp)) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NodeAvatar(node.title, node.color, size = 32.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(node.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            node.destination + if (node.session != "default") " · ${node.session}" else "",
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
                            color = when (state) {
                                is Connection.State.Connected -> AgentStatus.Done.color()
                                is Connection.State.Connecting, is Connection.State.SettingUp -> AgentStatus.Working.color()
                                else -> MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }
            }
            item { SectionLabel(stringResource(R.string.workspaces)) }
            items(view?.workspaces.orEmpty(), key = { "w" + it.id }) { workspace ->
                DrawerRow(
                    selected = workspace.focused,
                    accent = accent,
                    onClick = { onWorkspace(workspace) },
                    leading = { StatusDot(workspace.status) },
                    title = workspace.label,
                    detail = workspaceDetail(workspace),
                    badge = workspace.number.toString(),
                    modifier = Modifier.testTag("workspace:${workspace.label}"),
                    menu = { close ->
                        GlassMenuItem(stringResource(R.string.rename_workspace), Icons.Default.Edit, onClick = { close(); onRenameWorkspace(workspace) })
                        GlassMenuItem(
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
                    accent = accent,
                    onClick = onNewWorkspace,
                    leading = { Icon(Icons.Default.Add, null, Modifier.size(24.dp), tint = accent) },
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
                        accent = accent,
                        onClick = { onAgent(agent) },
                        leading = { StatusDot(agent.status) },
                        title = agent.displayName,
                        detail = listOfNotNull(statusLabel(agent.status), workspace?.label, agent.title).joinToString(" · "),
                        detailLines = 2,
                    )
                }
            }
            if (machines.isNotEmpty()) {
                item { SectionLabel(stringResource(R.string.machines)) }
                items(machines, key = { "m" + it.key }) { machine ->
                    DrawerRow(
                        selected = machine.current,
                        accent = accent,
                        onClick = { onMachine(machine) },
                        leading = { NodeAvatar(machine.label, machine.color, size = 24.dp) },
                        title = machine.label,
                        detail = machine.target + if (machine.session != "default") " · ${machine.session}" else "",
                        modifier = Modifier.testTag("machine:${machine.label}"),
                    )
                }
            }
            item { Spacer(Modifier.size(8.dp)) }
        }
    }
}

/** A host or one of its saved machines in the drawer; [current] is this session's. */
data class MachineRow(
    val key: String,
    val label: String,
    val target: String,
    val session: String,
    val color: Int,
    val current: Boolean,
)

@Composable
private fun DrawerRow(
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    title: String,
    detail: String?,
    detailLines: Int = 1,
    badge: String? = null,
    modifier: Modifier = Modifier,
    /** Actions a long press offers; they receive a callback that closes the menu. */
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    val fill by animateColorAsState(if (selected) accent.copy(alpha = 0.18f) else Color.Transparent, label = "row")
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
            leading()
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                detail?.takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = detailLines, overflow = TextOverflow.Ellipsis)
                }
            }
            badge?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
fun statusLabel(status: AgentStatus): String? = when (status) {
    AgentStatus.Working -> stringResource(R.string.status_working)
    AgentStatus.Blocked -> stringResource(R.string.status_blocked)
    AgentStatus.Done -> stringResource(R.string.status_done)
    AgentStatus.Idle -> stringResource(R.string.status_idle)
    AgentStatus.Unknown -> null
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
fun StatusDot(status: AgentStatus, small: Boolean = false) {
    val size = if (small) 8.dp else 10.dp
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        if (status != AgentStatus.Unknown) {
            Box(Modifier.size(size).clip(CircleShape).background(status.color()))
        } else {
            Box(Modifier.size(size).clip(CircleShape).background(Color.Transparent))
        }
    }
}
