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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import app.bellterm.ui.theme.belltermColorScheme
import app.bellterm.ui.theme.TerminalSchemes
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Color as ComposeColor

class MainActivity : ComponentActivity() {
    private val opened = mutableStateOf<Pair<String, String?>?>(null)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguages.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handle(intent)
        val app = application as BelltermApp
        val initialDark = app.settings.settings.value.themeMode.isDark(
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        )
        window.setBackgroundDrawable(ColorDrawable(belltermColorScheme(initialDark).background.toArgb()))
        setContent {
            val settings by app.settings.settings.collectAsState()
            val dark = settings.themeMode.isDark(isSystemInDarkTheme())
            BelltermTheme(dark = dark) {
                // Test tags double as resource ids, so UiAutomator end-to-end tests can find them.
                // Fade/scale transitions expose their parent. Keep this opaque
                // and outside AnimatedContent, including the system-bar insets.
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).semantics { testTagsAsResourceId = true }) {
                    Root(app, dark)
                }
            }
        }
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
        app.foreground = true
        // At most daily; a process kept alive by a connection still rechecks.
        app.scope.launch { app.updates.check(force = false) }
    }

    override fun onStop() {
        (application as BelltermApp).foreground = false
        super.onStop()
    }

    /**
     * Screens by name, so the current one survives recreation: `nodes`,
     * `session:<id>`, `edit:<id>` or `edit:`, `import`, `keys`, `known`, `settings`.
     */
    @Composable
    private fun Root(app: BelltermApp, dark: Boolean) {
        var screen by rememberSaveable { mutableStateOf("nodes") }
        var askPasswords by rememberSaveable { mutableStateOf<String?>(null) }
        val connections by app.connections.collectAsState()
        val preferences by app.settings.settings.collectAsState()
        opened.value?.let { (nodeId, _) ->
            if (connections.containsKey(nodeId) && screen != "session:$nodeId") screen = "session:$nodeId"
        }
        val terminalScheme = TerminalSchemes.forSettings(preferences, isSystemInDarkTheme())
        val inSession = screen.startsWith("session:")
        val barsDark = if (inSession) terminalScheme.dark else dark
        val windowBackground = if (inSession) {
            (0xff000000 or terminalScheme.background).toInt()
        } else {
            belltermColorScheme(dark).background.toArgb()
        }
        // The status/navigation icons follow the page actually being shown.
        DisposableEffect(barsDark, windowBackground) {
            window.setBackgroundDrawable(ColorDrawable(windowBackground))
            val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { barsDark }
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            onDispose {}
        }

        val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

        fun open(node: Node) {
            // A manual host switch supersedes the previous notification's destination.
            opened.value = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val live = app.connection(node.id)?.isOpen == true
            if (!live && app.passwordsToAsk(node).isNotEmpty()) {
                askPasswords = node.id
                return
            }
            app.connect(node, emptyMap())
            screen = "session:${node.id}"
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

        // Keep the navigator itself opaque in the destination's palette. A dark
        // terminal must never reveal the light app background between sessions.
        AnimatedContent(
            targetState = screen,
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
                            focusPane = opened.value?.takeIf { it.first == nodeId }?.second,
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
                        screen = "session:$nodeId"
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
