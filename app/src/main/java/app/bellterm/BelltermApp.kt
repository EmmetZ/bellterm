package app.bellterm

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import app.bellterm.core.Connection
import app.bellterm.core.HerdrSetup
import app.bellterm.core.Machine
import app.bellterm.core.Machines
import app.bellterm.core.Native
import app.bellterm.core.Routes
import app.bellterm.data.AppLanguages
import app.bellterm.data.AuthMethod
import app.bellterm.data.Keychain
import app.bellterm.data.Node
import app.bellterm.data.NodeStore
import app.bellterm.data.RouteException
import app.bellterm.data.RouteProblem
import app.bellterm.data.SettingsStore
import app.bellterm.data.UpdateChecker
import app.bellterm.core.NotificationRouter
import app.bellterm.service.postAgentNotification
import app.bellterm.service.ConnectionService
import app.bellterm.ui.terminal.FontManager
import app.bellterm.ui.theme.TerminalScheme
import app.bellterm.ui.theme.TerminalSchemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Process-wide state. Connections outlive activities, as Herdr sessions
 * outlive clients: leaving the screen keeps the attachment, and only an
 * explicit disconnect ends it. Disconnecting never stops the daemon.
 */
class BelltermApp : Application() {
    lateinit var nodes: NodeStore
        private set
    lateinit var keychain: Keychain
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var fonts: FontManager
        private set
    lateinit var updates: UpdateChecker
        private set

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _connections = MutableStateFlow<Map<String, Connection>>(emptyMap())
    val connections: StateFlow<Map<String, Connection>> = _connections

    internal val notifications = NotificationRouter { node, event -> postAgentNotification(node, event) }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguages.wrap(base))

    override fun onCreate() {
        super.onCreate()
        instance = this
        nodes = NodeStore(this)
        keychain = Keychain(this)
        settings = SettingsStore(this)
        fonts = FontManager(this)
        updates = UpdateChecker(this)
        scope.launch {
            settings.settings.map { Triple(it.terminalThemeMode, it.darkScheme, it.lightScheme) }
                .distinctUntilChanged().collect { refreshTerminalThemes() }
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_CONNECTION, getString(R.string.channel_connection), NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_AGENTS, getString(R.string.channel_agents), NotificationManager.IMPORTANCE_HIGH),
        )
        scope.launch(Dispatchers.IO) { keychain.ensureDevice(getString(R.string.device_key_name)) }
    }

    private fun terminalScheme() =
        TerminalSchemes.forSettings(
            settings.settings.value,
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        )

    private fun refreshTerminalThemes() {
        val connections = _connections.value
        if (connections.isEmpty()) return
        val theme = terminalScheme().toJson().toString()
        connections.values.forEach { it.setTheme(theme) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshTerminalThemes()
    }

    fun connection(nodeId: String): Connection? = _connections.value[nodeId]

    /**
     * Attach to [node] along its jump hosts, reusing a live connection.
     * [passwords] maps node IDs on the route to passwords typed for this
     * connection; [remember] saves them to the keychain, else any saved
     * password for those hops is forgotten. Hops without one use their saved
     * password.
     */
    fun connect(node: Node, passwords: Map<String, String>, remember: Boolean = false): Connection {
        _connections.value[node.id]?.takeIf { it.isOpen }?.let { return it }
        _connections.value[node.id]?.close()
        val connection = Connection(node) { source, os ->
            scope.launch {
                if (_connections.value[node.id] === source) nodes.recordHostOs(node, os)
            }
        }
        _connections.value = _connections.value + (node.id to connection)
        nodes.touch(node)
        scope.launch(Dispatchers.IO) {
            val initialTheme = terminalScheme()
            val document = routeDocument(node, passwords, remember, initialTheme).getOrElse {
                connection.fail(it.message.orEmpty())
                return@launch
            }
            connection.start(document) { event ->
                scope.launch {
                    if (_connections.value[node.id] === connection) notifications.deliver(node, event)
                }
            }
            // Settings can change while the route is loading and the connection has no native ID yet.
            withContext(Dispatchers.Main) {
                val currentTheme = terminalScheme()
                if (currentTheme != initialTheme) connection.setTheme(currentTheme.toJson().toString())
            }
        }
        ConnectionService.update(this)
        return connection
    }

    /** The route document for [node], or a failure whose message says why not. Call off the main thread. */
    private fun routeDocument(
        node: Node,
        passwords: Map<String, String>,
        remember: Boolean,
        scheme: TerminalScheme = terminalScheme(),
    ): Result<String> {
        val route = nodes.route(node).getOrElse {
            return Result.failure(IllegalStateException(routeMessage((it as? RouteException)?.problem)))
        }
        val hops = Routes.sshHops(route)
        if (hops.any { it.auth == AuthMethod.Key && (it.identityId ?: Keychain.DEVICE) == Keychain.DEVICE }) {
            keychain.ensureDevice(getString(R.string.device_key_name))
        }
        val missingKey = hops.firstOrNull { it.auth == AuthMethod.Key && keychain.get(it.identityId) == null }
        if (missingKey != null) {
            return Result.failure(IllegalStateException(getString(R.string.route_key_missing, missingKey.title)))
        }
        // A password typed but not remembered also clears any saved one,
        // which is how a rejected saved password is replaced or dropped.
        if (remember) passwords.forEach(keychain::savePassword) else passwords.keys.forEach(keychain::forgetPassword)
        return runCatching { Routes.document(route, nodes, keychain, passwords, this.settings.lastGrid, scheme) }
            .recoverCatching { throw IllegalStateException(getString(R.string.key_unreadable)) }
    }

    /**
     * Install or update Herdr on [node]'s host, only because the user asked,
     * then reconnect. The node's connection shows the progress and any failure.
     */
    fun setupHerdr(node: Node, passwords: Map<String, String>, remember: Boolean = false) {
        val connection = _connections.value[node.id] ?: return
        val current = nodes.get(node.id) ?: node
        connection.settingUp()
        scope.launch(Dispatchers.IO) {
            val document = routeDocument(current, passwords, remember).getOrElse {
                return@launch connection.setupFailed(HerdrSetup(null, it.message.orEmpty()))
            }
            val setup = try {
                HerdrSetup.parse(Native.setupHerdr(document))
            } catch (e: IOException) {
                HerdrSetup(null, e.message.orEmpty())
            }
            if (!setup.succeeded) return@launch connection.setupFailed(setup)
            withContext(Dispatchers.Main) {
                // Leaving the screen meanwhile disconnects; then there is nothing to resume.
                if (_connections.value[node.id] === connection) reconnect(current, passwords, remember)
            }
        }
    }

    /**
     * The machines Herdr on [host] saved, reached over a connection of their
     * own. Uses saved passwords only. Call off the main thread.
     */
    fun machines(host: Node): Result<List<Machine>> {
        if (passwordsToAsk(host).isNotEmpty()) return Result.failure(IllegalStateException(getString(R.string.machines_need_password)))
        val document = routeDocument(host, emptyMap(), remember = false).getOrElse { return Result.failure(it) }
        return runCatching { Machines.parse(Native.listMachines(document)) }
    }

    /** Nodes on [node]'s route that sign in with a password and have none saved. */
    fun passwordsToAsk(node: Node): List<Node> =
        nodes.route(node).getOrNull()?.let { route -> Routes.unsavedPasswordHops(route) { keychain.hasPassword(it.id) } }.orEmpty()

    private fun routeMessage(problem: RouteProblem?): String = when (problem) {
        is RouteProblem.MissingJump -> getString(R.string.route_missing_jump, problem.node.title)
        is RouteProblem.Loop -> getString(R.string.route_loop, problem.node.title)
        RouteProblem.TooLong, null -> getString(R.string.route_too_long, Node.MAX_HOPS)
    }

    /** Retry after the user trusted a host key or changed credentials. */
    fun reconnect(node: Node, passwords: Map<String, String>, remember: Boolean = false): Connection {
        disconnect(node.id)
        return connect(nodes.get(node.id) ?: node, passwords, remember)
    }

    fun disconnect(nodeId: String) {
        _connections.value[nodeId]?.close()
        _connections.value = _connections.value - nodeId
        ConnectionService.update(this)
    }

    fun disconnectAll() {
        _connections.value.values.forEach { it.close() }
        _connections.value = emptyMap()
        ConnectionService.update(this)
    }

    companion object {
        const val CHANNEL_CONNECTION = "connection"
        const val CHANNEL_AGENTS = "agents"

        lateinit var instance: BelltermApp
            private set
    }
}
