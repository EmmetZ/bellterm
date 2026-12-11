package app.bellterm.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.bellterm.R
import app.bellterm.core.AgentStatus
import app.bellterm.ui.theme.colorOn

@Composable
internal fun AgentStatusDot(status: AgentStatus, background: Color, modifier: Modifier) {
    if (status == AgentStatus.Unknown) return
    val color = status.colorOn(background)
    Box(
        if (status == AgentStatus.Idle) modifier.border(1.5.dp, color, CircleShape)
        else modifier.background(color, CircleShape),
    )
}

@Composable
internal fun AgentStatus.label(): String? = when (this) {
    AgentStatus.Working -> stringResource(R.string.status_working)
    AgentStatus.Blocked -> stringResource(R.string.status_blocked)
    AgentStatus.Done -> stringResource(R.string.status_done)
    AgentStatus.Idle -> stringResource(R.string.status_idle)
    AgentStatus.Unknown -> null
}
