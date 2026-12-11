package app.bellterm.core

import app.bellterm.data.Node
import org.json.JSONObject

data class AgentNotification(val title: String, val body: String?, val pane: String?, val kind: Kind) {
    enum class Kind { Finished, NeedsAttention, UpdateInstalled, Custom }

    companion object {
        fun parse(event: JSONObject) = AgentNotification(
            title = event.getString("title"),
            body = event.optString("body").takeUnless { event.isNull("body") },
            pane = event.optString("pane").takeUnless { event.isNull("pane") },
            kind = Kind.entries.firstOrNull { it.name == event.optString("kind") } ?: Kind.Custom,
        )
    }
}

/** Delivery and screen changes both run on the main thread. Pane IDs are local to a node. */
internal class NotificationRouter(private val post: (Node, AgentNotification) -> Unit) {
    class Screen(
        val nodeId: String,
        val hasWindowFocus: () -> Boolean,
        val focusedPane: () -> String?,
        val show: (AgentNotification) -> Unit,
    )

    var screen: Screen? = null

    fun deliver(node: Node, event: AgentNotification) {
        val visible = screen
        if (visible == null || visible.nodeId != node.id || !visible.hasWindowFocus()) {
            post(node, event)
        } else if (event.pane == null || event.pane != visible.focusedPane()) {
            visible.show(event)
        }
    }
}
