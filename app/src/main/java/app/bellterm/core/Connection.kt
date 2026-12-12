package app.bellterm.core

import app.bellterm.data.Node
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.IOException

/** Lifecycle and event operations on a native session. */
internal interface Sessions {
    fun connect(configJson: String): Long
    fun nextEvent(id: Long, timeoutMs: Int): String?
    fun setSurfaceActive(id: Long, active: Boolean)
    fun disconnect(id: Long)
}

private object NativeSessions : Sessions {
    override fun connect(configJson: String) = Native.connect(configJson)
    override fun nextEvent(id: Long, timeoutMs: Int) = Native.nextEvent(id, timeoutMs)
    override fun setSurfaceActive(id: Long, active: Boolean) = Native.setSurfaceActive(id, active)
    override fun disconnect(id: Long) = Native.disconnect(id)
}

/**
 * One attached daemon. A reader thread drains the native event queue and
 * publishes the latest frame and shell view as state; the UI renders whatever
 * is current, so it never falls behind the daemon.
 */
class Connection internal constructor(
    val node: Node,
    val route: List<Node> = listOf(node),
    private val sessions: Sessions = NativeSessions,
    private val onHostOs: (Connection, String) -> Unit = { _, _ -> },
) {
    sealed interface State {
        data object Connecting : State
        data class Connected(val serverVersion: String) : State
        data class Disconnected(val reason: String = "") : State
        /** [host] is `address:port` of the hop whose key is not trusted, [hop] its place in the route. */
        data class UntrustedHostKey(val hop: Int, val host: String, val fingerprint: String, val changed: Boolean) : State
        /** Hop number [hop] of the route, [host] as `address:port`, refused its key or password. */
        data class AuthRejected(val hop: Int, val host: String) : State
        /** The route could not be built or the connection could not be started. */
        data class Failed(val reason: String) : State
        /** The host closed the bridge before any Herdr answered: none is installed, or none works. */
        data object HerdrMissing : State
        /** Herdr is being installed or updated on the host, at the user's request. */
        data object SettingUp : State
        /** Installing or updating Herdr failed; [output] is the end of what the host printed. */
        data class SetupFailed(val exitStatus: Int?, val output: String) : State
        /**
         * Herdr on the host and this app cannot work together; updating one
         * fixes it, not retrying. [daemonOutdated] says which: the host's
         * Herdr when true, else this app. [minVersion] is the oldest Herdr
         * this app accepts.
         */
        data class Incompatible(val daemonOutdated: Boolean, val serverVersion: String?, val minVersion: String) : State {
            companion object {
                fun parse(event: JSONObject) = Incompatible(
                    daemonOutdated = event.optString("outdated") != "app",
                    serverVersion = event.optString("server_version").takeUnless { event.isNull("server_version") || it.isBlank() },
                    minVersion = event.optString("min_version"),
                )
            }
        }
    }

    /**
     * A question [host], hop number [hop] of the route, asks before it lets
     * the sign-in through, such as a one-time code. [name], [instructions]
     * and [text] are the host's own words; [echo] says whether the answer may
     * be shown while typed.
     */
    data class AuthPrompt(
        val id: Long,
        val hop: Int,
        val host: String,
        val name: String,
        val instructions: String,
        val text: String,
        val echo: Boolean,
    ) {
        companion object {
            fun parse(event: JSONObject) = AuthPrompt(
                id = event.optLong("id"),
                hop = event.optInt("hop"),
                host = event.optString("host"),
                name = event.optString("name"),
                instructions = event.optString("instructions"),
                text = event.optString("prompt"),
                echo = event.optBoolean("echo"),
            )
        }
    }

    sealed interface Event {
        data class Clipboard(val text: String) : Event
        data class Problem(val message: String, val method: String? = null) : Event
        data object SurfaceResumeDelayed : Event
        data object Bell : Event
    }

    private val _state = MutableStateFlow<State>(State.Connecting)
    val state: StateFlow<State> = _state
    private val _view = MutableStateFlow<ShellView?>(null)
    val view: StateFlow<ShellView?> = _view
    private val _frame = MutableStateFlow<RenderFrame?>(null)
    val frame: StateFlow<RenderFrame?> = _frame
    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 32)
    val events: SharedFlow<Event> = _events
    private val _authPrompt = MutableStateFlow<AuthPrompt?>(null)

    /** The question a host is waiting on while connecting, if any. */
    val authPrompt: StateFlow<AuthPrompt?> = _authPrompt

    @Volatile
    private var id = 0L

    @Volatile
    private var closed = false

    // Assigned and cancelled on the main thread. Cancellation cannot interrupt a JNI call.
    internal var startup: Job? = null
    private var started = false
    private var visibleScreens = 0

    internal val surfaceVisible: Boolean get() = synchronized(this) { !closed && visibleScreens > 0 }

    /** A connection can outlive a screen, or briefly have two during activity recreation. */
    internal fun showSurface() = synchronized(this) {
        if (++visibleScreens == 1 && id != 0L) sessions.setSurfaceActive(id, true)
    }

    internal fun hideSurface() = synchronized(this) {
        if (visibleScreens > 0 && --visibleScreens == 0 && id != 0L) sessions.setSurfaceActive(id, false)
    }

    /** The grid the view wants; re-sent once the daemon's boot is known. */
    @Volatile
    private var grid: IntArray? = null

    val isOpen: Boolean get() = !closed && _state.value.let { it is State.Connecting || it is State.Connected }

    /** [configJson] is the route document; it holds secrets and is not kept. */
    fun start(configJson: String, onNotification: (AgentNotification) -> Unit) {
        synchronized(this) {
            if (closed || started) return
            started = true
        }
        val session = try {
            sessions.connect(configJson)
        } catch (e: IOException) {
            fail(e.message.orEmpty())
            return
        }
        // Connect outside the lock. The visibility setter only wakes the native screen thread.
        val accepted = synchronized(this) {
            if (!closed) {
                id = session
                if (!surfaceVisible) sessions.setSurfaceActive(session, false)
            }
            !closed
        }
        if (!accepted) {
            sessions.disconnect(session)
            return
        }
        Thread({ pump(session, onNotification) }, "bellterm-events").apply { isDaemon = true }.start()
    }

    private fun transition(state: State) = synchronized(this) {
        if (!closed) _state.value = state
    }

    fun fail(reason: String) = transition(State.Failed(reason))

    fun settingUp() = transition(State.SettingUp)

    fun setupFailed(outcome: HerdrSetup) = transition(State.SetupFailed(outcome.exitStatus, outcome.output))

    private fun pump(session: Long, onNotification: (AgentNotification) -> Unit) {
        while (!closed && id == session) {
            // Data and disconnect both wake this wait. No twice-per-second idle polling.
            val json = sessions.nextEvent(session, 60_000) ?: continue
            if (live() != session) return
            val event = JSONObject(json)
            when (event.optString("type")) {
                "frame" -> Native.takeFrame(session)?.let { RenderFrame.parse(it) }?.let { _frame.value = it }
                "snapshot" -> Native.takeView(session)?.let {
                    val first = _view.value == null
                    _view.value = ShellView.parse(it)
                    // A resize before the first snapshot had no boot to carry.
                    if (first) grid?.let { g -> Native.resize(session, g[0], g[1], g[2], g[3]) }
                }
                "connected" -> {
                    _authPrompt.value = null
                    transition(State.Connected(event.optString("server_version")))
                }
                "host_os" -> onHostOs(this, event.getString("id"))
                "auth_prompt" -> synchronized(this) {
                    if (!closed) _authPrompt.value = AuthPrompt.parse(event)
                }
                "notification" -> onNotification(AgentNotification.parse(event))
                "clipboard" -> _events.tryEmit(Event.Clipboard(event.optString("text")))
                "bell" -> _events.tryEmit(Event.Bell)
                "rejected" -> _events.tryEmit(Event.Problem(event.optString("reason")))
                "surface_resume_delayed" -> _events.tryEmit(Event.SurfaceResumeDelayed)
                "version_mismatch" -> transition(State.Incompatible.parse(event))
                "herdr_missing" -> {
                    transition(State.HerdrMissing)
                    finish(session)
                    return
                }
                "auth_rejected" -> {
                    transition(State.AuthRejected(event.optInt("hop"), event.optString("host")))
                    finish(session)
                    return
                }
                "host_key" -> {
                    transition(
                        State.UntrustedHostKey(
                            event.optInt("hop"),
                            event.optString("host"),
                            event.optString("fingerprint"),
                            event.optBoolean("changed"),
                        ),
                    )
                    finish(session)
                    return
                }
                "disconnected", "closed" -> {
                    if (_state.value !is State.Incompatible) {
                        transition(State.Disconnected(event.optString("reason")))
                    }
                    finish(session)
                    return
                }
            }
        }
    }

    private fun finish(session: Long) {
        synchronized(this) {
            if (id != session) return
            id = 0
            _authPrompt.value = null
        }
        sessions.disconnect(session)
    }

    /** The ID input and requests go to, or 0 when not connected. */
    private fun live(): Long = if (closed) 0 else id

    fun close() {
        val session = synchronized(this) {
            if (closed) return
            closed = true
            val current = id
            id = 0
            _authPrompt.value = null
            _state.value = State.Disconnected()
            current
        }
        startup?.cancel()
        if (session != 0L) sessions.disconnect(session)
    }

    fun key(pane: String?, keyCode: Int, metaState: Int, unicode: Int, repeat: Boolean): Boolean =
        live().let { it != 0L && Native.key(it, pane, keyCode, metaState, unicode, repeat) }

    fun chord(pane: String?, codepoint: Int, metaState: Int) {
        live().takeIf { it != 0L }?.let { Native.chord(it, pane, codepoint, metaState) }
    }

    fun text(pane: String?, text: String) {
        live().takeIf { it != 0L }?.let { Native.text(it, pane, text) }
    }

    fun paste(pane: String?, text: String) {
        live().takeIf { it != 0L }?.let { Native.paste(it, pane, text) }
    }

    fun touch(pane: String, kind: Int, column: Int, row: Int, lines: Int = 1) {
        live().takeIf { it != 0L }?.let { Native.touch(it, pane, kind, column, row, lines) }
    }

    fun resize(cols: Int, rows: Int, cellWidth: Int, cellHeight: Int) {
        grid = intArrayOf(cols, rows, cellWidth, cellHeight)
        live().takeIf { it != 0L }?.let { Native.resize(it, cols, rows, cellWidth, cellHeight) }
    }

    /** Gives the host [answer] to [prompt]; connecting goes on, and the host may ask again. */
    fun answerPrompt(prompt: AuthPrompt, answer: String) {
        if (!_authPrompt.compareAndSet(prompt, null)) return
        live().takeIf { it != 0L }?.let { Native.answerPrompt(it, prompt.id, answer) }
    }

    /** Declines [prompt], which ends the connection attempt. */
    fun cancelPrompt(prompt: AuthPrompt) {
        if (!_authPrompt.compareAndSet(prompt, null)) return
        live().takeIf { it != 0L }?.let { Native.cancelPrompt(it, prompt.id) }
    }

    fun setTheme(themeJson: String) {
        live().takeIf { it != 0L }?.let { Native.setTheme(it, themeJson) }
    }

    fun selectionText(startColumn: Int, startRow: Int, endColumn: Int, endRow: Int): String =
        live().takeIf { it != 0L }?.let { Native.selectionText(it, startColumn, startRow, endColumn, endRow) } ?: ""

    /** Invokes a Herdr endpoint method; failures surface as [Event.Problem]. */
    fun request(method: String, params: JSONObject) {
        val session = live()
        if (session == 0L) return
        try {
            Native.request(session, method, params.toString())
        } catch (e: IOException) {
            _events.tryEmit(Event.Problem(e.message.orEmpty(), method))
        }
    }

    // Herdr's own verbs, as its other clients use them.
    fun focusWorkspace(id: String) = request("workspace.focus", JSONObject().put("workspace_id", id))
    fun focusTab(id: String) = request("tab.focus", JSONObject().put("tab_id", id))
    fun focusPane(id: String) = request("pane.focus", JSONObject().put("pane_id", id))
    /** A blank [label] leaves the name to Herdr, which numbers the tab. */
    fun newTab(workspace: String, label: String = "") = request(
        "tab.create",
        JSONObject().put("workspace_id", workspace).put("focus", true).apply {
            label.trim().takeIf { it.isNotEmpty() }?.let { put("label", it) }
        },
    )
    fun closeTab(id: String) = request("tab.close", JSONObject().put("tab_id", id))
    fun renameTab(id: String, label: String) = request("tab.rename", JSONObject().put("tab_id", id).put("label", label))
    fun split(pane: String, direction: String) =
        request("pane.split", JSONObject().put("target_pane_id", pane).put("direction", direction).put("focus", true))
    fun closePane(id: String) = request("pane.close", JSONObject().put("pane_id", id))
    fun toggleZoom(id: String) = request("pane.zoom", JSONObject().put("pane_id", id).put("mode", "toggle"))
    fun newWorkspace(source: String?) = request(
        "workspace.create",
        JSONObject().put("focus", true).apply { source?.let { put("source_workspace_id", it) } },
    )
    fun renameWorkspace(id: String, label: String) =
        request("workspace.rename", JSONObject().put("workspace_id", id).put("label", label))
    fun closeWorkspace(id: String) = request("workspace.close", JSONObject().put("workspace_id", id))
}
