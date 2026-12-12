package app.bellterm.core

import app.bellterm.data.Node
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionTest {
    private val node = Node(name = "host", address = "test.invalid", user = "dev")

    private class FakeSessions : Sessions {
        var opens = 0
        val releases = mutableListOf<Long>()
        val visibility = mutableListOf<Boolean>()
        var duringConnect: () -> Unit = {}
        var duringPoll: () -> Unit = {}
        val polling = CountDownLatch(1)
        val released = CountDownLatch(1)

        override fun connect(configJson: String): Long {
            opens++
            duringConnect()
            return 42L
        }

        override fun nextEvent(id: Long, timeoutMs: Int): String {
            polling.countDown()
            duringPoll()
            return """{"type":"closed","reason":"done"}"""
        }

        override fun setSurfaceActive(id: Long, active: Boolean) {
            visibility.add(active)
        }

        override fun disconnect(id: Long) {
            releases.add(id)
            released.countDown()
        }
    }

    private val sessions = FakeSessions()
    private val connection = Connection(node, sessions = sessions)

    @Test
    fun onlyTheFirstAndLastVisibleScreensChangeTheNativeSubscription() {
        sessions.duringPoll = { sessions.released.await(5, TimeUnit.SECONDS) }
        connection.start("{}") {}
        try {
            assertTrue(sessions.polling.await(5, TimeUnit.SECONDS))
            assertEquals(listOf(false), sessions.visibility)
            connection.showSurface()
            connection.showSurface()
            connection.hideSurface()
            assertEquals(listOf(false, true), sessions.visibility)
            connection.hideSurface()
            connection.showSurface()
            assertEquals(listOf(false, true, false, true), sessions.visibility)
        } finally {
            connection.close()
        }
        connection.hideSurface()
        connection.showSurface()
        assertFalse(connection.surfaceVisible)
        assertEquals(listOf(false, true, false, true), sessions.visibility)
    }

    @Test
    fun visibleAtStartupKeepsTheDefaultSubscription() {
        connection.showSurface()
        connection.start("{}") {}
        assertTrue(sessions.released.await(5, TimeUnit.SECONDS))
        assertTrue(sessions.visibility.isEmpty())
    }

    @Test
    fun leavingDuringConnectPausesAsSoonAsTheHandleArrives() {
        connection.showSurface()
        sessions.duringConnect = { connection.hideSurface() }
        connection.start("{}") {}
        assertTrue(sessions.released.await(5, TimeUnit.SECONDS))
        assertEquals(listOf(false), sessions.visibility)
    }

    @Test
    fun cancelWhilePreparingTheRouteNeverStartsNative() {
        connection.close()
        connection.start("{}") {}
        connection.fail("late failure")
        assertEquals(0, sessions.opens)
        assertFalse(connection.isOpen)
        assertEquals(Connection.State.Disconnected(), connection.state.value)
    }

    @Test
    fun cancelBeforeNativeReturnsReleasesTheHandleWithoutStartingAReader() {
        val entered = CountDownLatch(1)
        val resume = CountDownLatch(1)
        sessions.duringConnect = {
            entered.countDown()
            if (!resume.await(5, TimeUnit.SECONDS)) throw IOException("close blocked on native connect")
        }
        val worker = Thread { connection.start("{}") {} }
        worker.start()
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        connection.close()
        resume.countDown()
        worker.join(5_000)
        assertFalse(worker.isAlive)
        connection.close()
        assertEquals(listOf(42L), sessions.releases)
        assertEquals(1L, sessions.polling.count)
        assertEquals(Connection.State.Disconnected(), connection.state.value)
    }

    @Test
    fun nativeFailureAfterCloseLeavesTheConnectionDisconnected() {
        sessions.duringConnect = {
            connection.close()
            throw IOException("cancelled")
        }
        connection.start("{}") {}
        assertEquals(Connection.State.Disconnected(), connection.state.value)
        assertFalse(connection.isOpen)
        assertTrue(sessions.releases.isEmpty())
    }

    @Test
    fun nativeEndAndRepeatedCloseReleaseOnlyOnce() {
        connection.start("{}") {}
        assertTrue(sessions.released.await(5, TimeUnit.SECONDS))
        assertEquals(Connection.State.Disconnected("done"), connection.state.value)
        connection.close()
        connection.close()
        connection.start("{}") {}
        assertEquals(1, sessions.opens)
        assertEquals(listOf(42L), sessions.releases)
    }
}
