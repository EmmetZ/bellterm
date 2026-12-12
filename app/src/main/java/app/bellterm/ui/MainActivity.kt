package app.bellterm.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import app.bellterm.BelltermApp
import app.bellterm.data.AppLanguages
import app.bellterm.data.Node
import app.bellterm.ui.components.PasswordsDialog
import app.bellterm.ui.keys.KeysScreen
import app.bellterm.ui.keys.KnownHostsScreen
import app.bellterm.ui.nodes.ImportConfigScreen
import app.bellterm.ui.nodes.NodeEditor
import app.bellterm.ui.nodes.NodesNavigation
import app.bellterm.ui.nodes.NodesScreen
import app.bellterm.ui.session.SessionScreen
import app.bellterm.ui.settings.SettingsScreen
import app.bellterm.ui.theme.BelltermTheme
import app.bellterm.ui.theme.TerminalScheme
import app.bellterm.ui.theme.TerminalSchemes
import app.bellterm.ui.theme.belltermColorScheme
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color as ComposeColor

class MainActivity : ComponentActivity() {
    private val opened = mutableStateOf<Pair<String, String?>?>(null)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguages.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        val app = application as BelltermApp
        val initialDark = app.settings.settings.value.themeMode.isDark(
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        )
        applyWindowTheme(initialDark, belltermColorScheme(initialDark).background.toArgb())
        setContent {
            val settings by app.settings.settings.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val dark = settings.themeMode.isDark(systemDark)
            val terminalScheme = TerminalSchemes.forSettings(settings, systemDark)
            BelltermTheme(dark = dark) {
                // Test tags double as resource ids, so UiAutomator end-to-end tests can find them.
                Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                    Root(app, dark, terminalScheme)
                }
            }
        }
    }

    private fun applyWindowTheme(dark: Boolean, background: Int) {
        window.setBackgroundDrawable(ColorDrawable(background))
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val node = intent?.getStringExtra(EXTRA_NODE) ?: return
        opened.value = node to intent.getStringExtra(EXTRA_PANE)
    }

    override fun onStart() {
        super.onStart()
        val app = application as BelltermApp
        // At most daily; a process kept alive by a connection still rechecks.
        app.scope.launch { app.updates.check(force = false) }
    }

    /**
     * Screens by name, so the current one survives recreation: `nodes`,
     * `session:<id>`, `edit:<id>` or `edit:`, `import`, `keys`, `known`, `settings`.
     */
    @Composable
    private fun Root(app: BelltermApp, appDark: Boolean, terminalScheme: TerminalScheme) {
        var screen by rememberSaveable { mutableStateOf("nodes") }
        var askPasswords by rememberSaveable { mutableStateOf<String?>(null) }
        var startWithDrawer by remember { mutableStateOf(false) }
        val connections by app.connections.collectAsState()
        opened.value?.let { (nodeId, _) ->
            if (connections.containsKey(nodeId) && screen != "session:$nodeId") {
                startWithDrawer = false
                screen = "session:$nodeId"
            }
        }
        val session = screen.startsWith("session:")
        val barsDark = if (session) terminalScheme.dark else appDark
        val windowBackground = if (session) {
            (0xff000000 or terminalScheme.background).toInt()
        } else {
            belltermColorScheme(appDark).background.toArgb()
        }
        DisposableEffect(barsDark, windowBackground, session) {
            applyWindowTheme(barsDark, windowBackground)
            // The terminal paints its own navigation background, including the drawer scrim.
            window.isNavigationBarContrastEnforced = !session
            onDispose {}
        }
        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

        // AnimatedContent creates a fresh drawer for each session. Carry over
        // the drawer only for manual switches, including after a password prompt.
        fun enterSession(nodeId: String) {
            startWithDrawer = session
            screen = "session:$nodeId"
        }

        fun open(selected: Node) {
            val node = app.nodes.get(selected.id) ?: return
            // A manual host switch supersedes the previous notification's destination.
            opened.value = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (!app.canReuse(node) && app.passwordsToAsk(node).isNotEmpty()) {
                askPasswords = node.id
                return
            }
            app.connect(node, emptyMap())
            enterSession(node.id)
        }

        val navigation = object : NodesNavigation {
            override fun open(node: Node) = open(node)
            override fun edit(node: Node?) { screen = "edit:${node?.id.orEmpty()}" }
            override fun importConfig() { screen = "import" }
            override fun keys() { screen = "keys" }
            override fun knownHosts() { screen = "known" }
            override fun settings() { screen = "settings" }
        }
        val home = { screen = "nodes" }

        AnimatedContent(
            targetState = screen,
            // Keep transitions opaque in the destination's palette.
            modifier = Modifier.fillMaxSize().background(ComposeColor(windowBackground)),
            transitionSpec = {
                if (initialState.startsWith("session:") && targetState.startsWith("session:")) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(220, delayMillis = 40)) + scaleIn(tween(260), initialScale = 0.97f)) togetherWith
                        (fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 1.02f))
                }
            },
            label = "screen",
        ) { target ->
            when {
                target == "keys" -> KeysScreen(app, onBack = home)
                target == "known" -> KnownHostsScreen(app, onBack = home)
                target == "settings" -> SettingsScreen(app, onBack = home)
                target == "import" -> ImportConfigScreen(app, onDone = home)
                target.startsWith("edit:") -> NodeEditor(app, app.nodes.get(target.removePrefix("edit:").ifEmpty { null }), onDone = home)
                target.startsWith("session:") -> {
                    val nodeId = target.removePrefix("session:")
                    // Navigation can precede collection of connect()'s new map.
                    // Keep observing replacements, and use the current app map until collected.
                    val connection = connections[nodeId] ?: app.connection(nodeId)
                    if (connection == null) {
                        LaunchedEffect(target, screen) {
                            // Outgoing animated pages must not navigate the active page.
                            if (screen == target && app.connection(nodeId) == null) {
                                if (opened.value?.first == nodeId) opened.value = null
                                screen = "nodes"
                            }
                        }
                    } else {
                        SessionScreen(
                            app = app,
                            connection = connection,
                            scheme = terminalScheme,
                            active = screen == target,
                            initialDrawerOpen = startWithDrawer,
                            focusPane = opened.value?.takeIf { it.first == nodeId }?.second,
                            onPaneOpened = { pane -> if (opened.value == (nodeId to pane)) opened.value = null },
                            onLeave = {
                                opened.value = null
                                screen = "nodes"
                            },
                            onOpen = { open(it) },
                        )
                    }
                }
                else -> NodesScreen(app, navigation)
            }
        }

        askPasswords?.let { nodeId ->
            val node = app.nodes.get(nodeId)
            val hops = node?.let(app::passwordsToAsk)
            if (node == null || hops.isNullOrEmpty()) {
                askPasswords = null
            } else {
                PasswordsDialog(
                    hops = hops,
                    onConnect = { secrets, remember ->
                        askPasswords = null
                        app.connect(node, secrets, remember)
                        enterSession(nodeId)
                    },
                    onDismiss = { askPasswords = null },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_NODE = "node"
        private const val EXTRA_PANE = "pane"

        fun intent(context: Context, nodeId: String, pane: String?) = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_NODE, nodeId)
            .putExtra(EXTRA_PANE, pane)
    }
}
