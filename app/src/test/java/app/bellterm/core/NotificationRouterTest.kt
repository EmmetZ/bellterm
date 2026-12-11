package app.bellterm.core

import app.bellterm.data.Node
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationRouterTest {
    private val host = Node(id = "a", name = "A", address = "a", user = "dev")
    private val note = AgentNotification.parse(
        JSONObject("""{"type":"notification","kind":"Finished","title":"codex finished","body":"repo · 1","pane":"w1:p1"}"""),
    )
    private val banners = mutableListOf<AgentNotification>()
    private val posted = mutableListOf<Pair<Node, AgentNotification>>()
    private val router = NotificationRouter { node, event -> posted.add(node to event) }
    private var focused = true
    private var pane: String? = "w1:p1"

    init {
        router.screen = NotificationRouter.Screen(host.id, { focused }, { pane }, banners::add)
    }

    @Test fun onlyTheFocusedPaneIsQuiet() {
        assertEquals(AgentNotification.Kind.Finished, note.kind)
        router.deliver(host, note)
        pane = "w1:p2"
        router.deliver(host, note)
        assertEquals(listOf(note), banners)
        assertEquals(emptyList<Pair<Node, AgentNotification>>(), posted)
    }

    @Test fun backgroundOtherHostAndNoSessionEachPostOnce() {
        focused = false
        router.deliver(host, note)
        focused = true
        val other = host.copy(id = "b")
        router.deliver(other, note)
        router.screen = null
        router.deliver(host, note)
        assertEquals(listOf(host to note, other to note, host to note), posted)
        assertEquals(emptyList<AgentNotification>(), banners)
    }

    @Test fun aMessageWithoutAPaneCanStillBeShown() {
        pane = null
        val custom = note.copy(kind = AgentNotification.Kind.Custom, pane = null)
        router.deliver(host, custom)
        assertEquals(listOf(custom), banners)
    }
}
