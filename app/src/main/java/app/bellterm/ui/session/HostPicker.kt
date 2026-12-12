package app.bellterm.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import app.bellterm.R
import app.bellterm.core.Connection
import app.bellterm.core.Machine
import app.bellterm.data.HostIcon
import app.bellterm.data.Node
import app.bellterm.ui.components.NodeAvatar
import app.bellterm.ui.theme.color
import app.bellterm.ui.theme.readableOn

@Composable
internal fun HostPicker(
    node: Node,
    state: Connection.State,
    hosts: List<Node>,
    onHost: (Node) -> Unit,
    machines: List<Machine>,
    onMachine: (Machine) -> Unit,
) {
    var expanded by remember(node.id) { mutableStateOf(false) }
    val others = remember(hosts, node.id) { hosts.filterNot { it.id == node.id } }
    val canSwitch = others.isNotEmpty() || machines.isNotEmpty()
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < colors.onSurface.luminance()
    val panel = if (dark) colors.surfaceContainerHighest else colors.surface
    val badge = state.color().copy(alpha = 0.1f).compositeOver(panel)
    val shape = RoundedCornerShape(15.dp)
    val inset = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Surface(modifier = inset, shape = shape, color = panel, shadowElevation = 1.dp) {
            HostRow(
                node.title, node.destination, node.session, node.color, node.displayIcon,
                state = state, badge = badge, enabled = canSwitch, modifier = Modifier.testTag("session:host_picker"),
            ) { expanded = true }
        }
        if (!expanded || !canSwitch) return@BoxWithConstraints

        // Anchor the whole card to the collapsed header. Only the popup measures the list.
        val dismiss = { expanded = false }
        val listHeight = maxHeight * 0.5f
        Popup(alignment = Alignment.TopStart, onDismissRequest = dismiss, properties = PopupProperties(focusable = true)) {
            Box(
                Modifier.size(maxWidth, maxHeight)
                    .background(Color.Black.copy(alpha = if (dark) 0.16f else 0.05f))
                    .pointerInput(Unit) { detectTapGestures { dismiss() } }
                    .semantics { testTagsAsResourceId = true },
            ) {
                Surface(modifier = inset, shape = shape, color = panel, shadowElevation = 6.dp) {
                    Column {
                        HostRow(
                            node.title, node.destination, node.session, node.color, node.displayIcon,
                            state = state, badge = badge, expanded = true, onClick = dismiss,
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = colors.onSurface.copy(alpha = 0.1f))
                        Column(
                            Modifier.heightIn(max = listHeight)
                                .testTag("session:host_list")
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 6.dp),
                        ) {
                            others.forEach { host ->
                                HostRow(host.title, host.destination, host.session, host.color, host.displayIcon) {
                                    dismiss()
                                    onHost(host)
                                }
                            }
                            if (machines.isNotEmpty()) {
                                Box(Modifier.padding(horizontal = 6.dp)) { SectionLabel(stringResource(R.string.machines)) }
                                machines.forEach { machine ->
                                    HostRow(machine.label, machine.target, machine.session, node.color) {
                                        dismiss()
                                        onMachine(machine)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HostRow(
    title: String,
    target: String,
    session: String,
    color: Int,
    icon: HostIcon? = null,
    modifier: Modifier = Modifier.testTag("machine:$title"),
    state: Connection.State? = null,
    badge: Color = Color.Unspecified,
    enabled: Boolean = true,
    expanded: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val header = state != null
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .semantics { if (expanded) selected = true }
            .clickable(
                enabled = enabled, role = Role.Button,
                onClickLabel = if (header && !expanded) stringResource(R.string.switch_host) else null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = if (header) 12.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            NodeAvatar(title, color, size = if (header) 34.dp else 30.dp, icon = icon)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    title, modifier = Modifier.weight(1f, fill = false),
                    style = if (header) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = if (header) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (state != null) ConnectionBadge(state, badge)
            }
            Text(
                if (session == "default") target else "$target · $session",
                style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (header && enabled) {
            Icon(
                if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.size(28.dp)
                    .background(if (expanded) colors.primaryContainer else colors.onSurface.copy(alpha = 0.05f), CircleShape)
                    .padding(4.dp),
                tint = if (expanded) colors.onPrimaryContainer else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConnectionBadge(state: Connection.State, fill: Color) {
    val label = when (state) {
        is Connection.State.Connected -> R.string.connected
        is Connection.State.Connecting -> R.string.connecting
        is Connection.State.SettingUp -> R.string.herdr_setup_pill
        else -> R.string.disconnected
    }
    val tone = state.color()
    Row(
        Modifier.background(fill, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(6.dp).background(tone, CircleShape))
        Text(
            stringResource(label), style = MaterialTheme.typography.labelSmall,
            color = tone.readableOn(fill), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
