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

    private fun reusable(node: Node, route: Result<List<Node>>): Connection? =
        connection(node.id)?.takeIf { it.isOpen && Routes.sameConnection(it.route, route.getOrNull().orEmpty()) }

    fun canReuse(node: Node): Boolean = reusable(node, nodes.route(node)) != null

    /**
     * Attach to [node] along its jump hosts, reusing a live connection.
     * [passwords] maps node IDs on the route to passwords typed for this
     * connection; [remember] saves them to the keychain, else any saved
     * password for those hops is forgotten. Hops without one use their saved
     * password.
     */
    fun connect(node: Node, passwords: Map<String, String>, remember: Boolean = false): Connection {
        // Resolve just once. The reuse check and the native connection must see the same hops.
        val route = nodes.route(node)
        if (passwords.isEmpty()) reusable(node, route)?.let { return it }
        _connections.value[node.id]?.close()
        val connection = Connection(node, route.getOrElse { listOf(node) }) { source, os ->
            scope.launch {
                if (_connections.value[node.id] === source) nodes.recordHostOs(node, os)
            }
        }
        _connections.value = _connections.value + (node.id to connection)
        nodes.touch(node)
        connection.startup = scope.launch(Dispatchers.IO) {
            val initialTheme = terminalScheme()
            val document = routeDocument(route, passwords, remember, connection, initialTheme).getOrElse {
                connection.fail(it.message.orEmpty())
                return@launch
            }
            connection.start(document) { event ->
                scope.launch {
                    if (_connections.value[node.id] === connection) notifications.deliver(nodes.get(node.id) ?: node, event)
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

    /** Build a route document from a snapshot of the nodes. Call off the main thread. */
    private fun routeDocument(
        resolved: Result<List<Node>>,
        passwords: Map<String, String>,
        remember: Boolean,
        owner: Connection? = null,
        scheme: TerminalScheme = terminalScheme(),
    ): Result<String> {
        val route = resolved.getOrElse {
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
        return runCatching {
            if (passwords.isNotEmpty()) synchronized(keychain) {
                // A cancelled attempt must not restore a deleted or replaced password.
                check(owner != null && connection(owner.node.id) === owner)
                if (remember) passwords.forEach(keychain::savePassword) else passwords.keys.forEach(keychain::forgetPassword)
            }
            Routes.document(route, nodes, keychain, passwords, this.settings.lastGrid, scheme)
        }.recoverCatching { throw IllegalStateException(getString(R.string.key_unreadable)) }
    }

    /**
     * Install or update Herdr on [node]'s host, only because the user asked,
     * then reconnect. The node's connection shows the progress and any failure.
     */
    fun setupHerdr(node: Node, passwords: Map<String, String>, remember: Boolean = false) {
        val connection = _connections.value[node.id] ?: return
        val current = nodes.get(node.id) ?: node
        val route = nodes.route(current)
        connection.settingUp()
        scope.launch(Dispatchers.IO) {
            val document = routeDocument(route, passwords, remember, connection).getOrElse {
                return@launch connection.setupFailed(HerdrSetup(null, it.message.orEmpty()))
            }
            if (_connections.value[node.id] !== connection) return@launch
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
        val document = routeDocument(nodes.route(host), emptyMap(), remember = false).getOrElse { return Result.failure(it) }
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

    fun affectedConnections(node: Node, passwordChanged: Boolean): List<Connection> =
        _connections.value.values.filter { Routes.affectedByEdit(it.route, node, passwordChanged) }

    /** Stop old routes before publishing the new destination. Never reconnect without a user action. */
    suspend fun saveNode(node: Node, password: String?, forgetPassword: Boolean): Boolean {
        val changed = password != null || forgetPassword
        disconnect(affectedConnections(node, changed))
        if (changed) {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    if (password != null) keychain.savePassword(node.id, password) else keychain.forgetPassword(node.id)
                }.isSuccess
            }
            if (!saved) return false
        }
        val renamed = connection(node.id) != null && nodes.get(node.id)?.title != node.title
        nodes.upsert(node)
        if (renamed) ConnectionService.update(this)
        return true
    }

    fun deleteNode(node: Node) {
        // Ordinary jump clients keep their settings, but their next route is direct.
        val removed = nodes.delete(node)
        disconnect(_connections.value.values.filter { it.node.id in removed || it.route.any { hop -> hop.id == node.id } })
        scope.launch(Dispatchers.IO) { removed.forEach(keychain::forgetPassword) }
    }

    fun disconnect(nodeId: String) = disconnect(listOfNotNull(connection(nodeId)))

    fun disconnectAll() = disconnect(_connections.value.values)

    private fun disconnect(connections: Collection<Connection>) {
        if (connections.isEmpty()) return
        _connections.value = _connections.value - connections.map { it.node.id }
        connections.forEach { it.close() }
        ConnectionService.update(this)
    }

    companion object {
        const val CHANNEL_CONNECTION = "connection"
        const val CHANNEL_AGENTS = "agents"

        lateinit var instance: BelltermApp
            private set
    }
}
