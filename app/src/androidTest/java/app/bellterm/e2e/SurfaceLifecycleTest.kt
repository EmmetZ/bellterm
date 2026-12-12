package app.bellterm.e2e

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import app.bellterm.BelltermApp
import app.bellterm.data.Node
import app.bellterm.ui.MainActivity
import java.net.InetAddress
import java.net.ServerSocket
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SurfaceLifecycleTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun stoppingAndLeavingTheTerminalHideItsSurfaceButKeepTheConnection() {
        val app = compose.activity.application as BelltermApp
        val scenario = compose.activityRule.scenario
        // Hold the SSH handshake on loopback while navigating with a real native session.
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 8_000
            val node = Node(name = "e2e-power", address = "127.0.0.1", port = server.localPort, user = "dev")
            compose.runOnUiThread { app.nodes.upsert(node) }
            try {
                compose.onNodeWithTag("node:${node.title}").performClick()
                server.accept().use {
                    compose.waitForIdle()
                    val connection = requireNotNull(app.connection(node.id))
                    assertTrue(connection.surfaceVisible)
                    scenario.moveToState(Lifecycle.State.CREATED)
                    assertFalse(connection.surfaceVisible)
                    assertTrue(connection.isOpen)
                    scenario.moveToState(Lifecycle.State.RESUMED)
                    compose.waitForIdle()
                    assertTrue(connection.surfaceVisible)
                    compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
                    compose.waitForIdle()
                    assertFalse(connection.surfaceVisible)
                    assertTrue(connection.isOpen)
                    compose.onNodeWithTag("node:${node.title}").performClick()
                    compose.waitForIdle()
                    assertSame(connection, app.connection(node.id))
                    assertTrue(connection.surfaceVisible)
                }
            } finally {
                compose.runOnUiThread { app.deleteNode(node) }
            }
        }
    }
}
