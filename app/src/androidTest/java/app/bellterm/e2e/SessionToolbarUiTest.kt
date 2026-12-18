package app.bellterm.e2e

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import app.bellterm.BelltermApp
import app.bellterm.R
import app.bellterm.core.AgentStatus
import app.bellterm.core.Connection
import app.bellterm.core.Machine
import app.bellterm.core.ShellView
import app.bellterm.core.Tab
import app.bellterm.data.ExtraKeyId
import app.bellterm.data.HostIcon
import app.bellterm.data.Node
import app.bellterm.data.ThemeMode
import app.bellterm.ui.glass.AppSnackbarHost
import app.bellterm.ui.glass.ToolbarAction
import app.bellterm.ui.session.AgentStatusDot
import app.bellterm.ui.session.SessionDrawer
import app.bellterm.ui.session.SessionScreen
import app.bellterm.ui.session.SessionToolbar
import app.bellterm.ui.terminal.ExtraKeysRow
import app.bellterm.ui.terminal.extraKey
import app.bellterm.ui.theme.BelltermTheme
import app.bellterm.ui.theme.TerminalChromeTheme
import app.bellterm.ui.theme.TerminalSchemes
import app.bellterm.ui.theme.terminalChromeColorScheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SessionToolbarUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun keyboardButtonStaysFixedAndTracksImeVisibility() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var visible by mutableStateOf(false)
        var toggles = 0
        compose.setContent {
            Box(Modifier.width(200.dp)) {
                ExtraKeysRow(
                    keys = ExtraKeyId.entries.map(::extraKey),
                    keyboardVisible = visible,
                    onToggleKeyboard = { toggles++ },
                    latched = 0,
                    onLatch = {},
                    onKey = { _, _, _ -> },
                    onText = {},
                )
            }
        }
        val button = compose.onNodeWithTag("session:keyboard")
        val bounds = button.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("key:${extraKey(ExtraKeyId.entries.last()).label}").performScrollTo().assertIsDisplayed()
        assertEquals(bounds, button.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithContentDescription(context.getString(R.string.show_keyboard)).performClick()
        compose.runOnIdle {
            assertEquals(1, toggles)
            visible = true
        }
        compose.onNodeWithContentDescription(context.getString(R.string.hide_keyboard)).performClick()
        compose.runOnIdle {
            assertEquals(2, toggles)
            visible = false
        }
        compose.onNodeWithContentDescription(context.getString(R.string.show_keyboard)).assertIsDisplayed()
    }

    @Test
    fun statusDotsAndNotificationUseTheSessionColours() {
        val darkScheme = TerminalSchemes.byId("bellterm-dark", dark = true)
        val lightScheme = TerminalSchemes.byId("bellterm-light", dark = false)
        var scheme by mutableStateOf(darkScheme)
        val darkColors = terminalChromeColorScheme(darkScheme)
        val snackbar = SnackbarHostState()
        compose.setContent {
            TerminalChromeTheme(scheme) {
                val colors = MaterialTheme.colorScheme
                Column(Modifier.width(300.dp).background(colors.surface)) {
                    Row {
                        for (status in AgentStatus.entries) {
                            AgentStatusDot(status, colors.surface, Modifier.size(16.dp).testTag(status.name))
                        }
                    }
                    AppSnackbarHost(snackbar, Modifier.testTag("notification"))
                }
                LaunchedEffect(snackbar) {
                    snackbar.showSnackbar("Background task completed", actionLabel = "Show", duration = SnackbarDuration.Indefinite)
                }
            }
        }
        val idle = compose.onNodeWithTag("Idle").captureToImage().toPixelMap()
        assertEquals(darkColors.surface.toArgb(), idle[idle.width / 2, idle.height / 2].toArgb())
        assertTrue((0 until idle.width / 2).any { idle[it, idle.height / 2].toArgb() == 0xffa6da95.toInt() })
        for ((status, expected) in mapOf("Working" to 0xffeed49f, "Blocked" to 0xffed8796, "Done" to 0xff8bd5ca)) {
            val dot = compose.onNodeWithTag(status).captureToImage().toPixelMap()
            assertEquals(status, expected.toInt(), dot[dot.width / 2, dot.height / 2].toArgb())
        }
        val dismissLabel = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.dismiss_notification)
        for (palette in listOf(darkScheme, lightScheme)) {
            compose.runOnIdle { scheme = palette }
            val colors = terminalChromeColorScheme(palette)
            val notification = compose.onNodeWithTag("notification").captureToImage().toPixelMap()
            assertEquals(colors.surfaceContainerHighest.toArgb(), notification[notification.width / 20, notification.height / 2].toArgb())

            val close = compose.onNodeWithContentDescription(dismissLabel, useUnmergedTree = true).captureToImage().toPixelMap()
            val foreground = colors.onSurface.toArgb()
            assertTrue("${palette.id} notification close icon uses the theme foreground", (0 until close.height).any { y ->
                (0 until close.width).any { x -> close[x, y].toArgb() == foreground }
            })
        }
    }

    @Test
    fun compactToolbarKeepsTabsAndActionsUsableOnANarrowScreen() {
        val labels = listOf("A very long terminal tab title that must not take over the toolbar") + (1..12).map { "Tab $it" }
        val tabs = labels.mapIndexed { index, label -> Tab("$index", "workspace", index, label, false, index == 0, AgentStatus.Idle) }
        var selected by mutableStateOf("0")
        var drawers = 0
        var menus = 0
        var renamed: String? = null
        var closed: String? = null
        compose.setContent {
            BelltermTheme(dark = true) {
                Box(Modifier.width(320.dp).background(MaterialTheme.colorScheme.background)) {
                    SessionToolbar(
                        title = "A long workspace title",
                        state = Connection.State.Connecting,
                        tabs = tabs,
                        selectedId = selected,
                        onDrawer = { drawers++ },
                        onTab = { selected = it },
                        onRename = { renamed = it.id },
                        onClose = { closed = it.id },
                    ) {
                        ToolbarAction(Icons.Default.MoreVert, "More", { menus++ }, modifier = Modifier.testTag("session:more"), size = 40.dp)
                    }
                }
            }
        }
        compose.onNodeWithTag("session:title").assertHeightIsEqualTo(44.dp)
        compose.onNodeWithTag("tab:${labels[0]}").assertHeightIsEqualTo(40.dp).assertIsSelected()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "theme-regressions").apply { mkdirs() }
        File(folder, "compact-toolbar-320dp.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithTag("session:tabs").performScrollToNode(hasTestTag("tab:Tab 12"))
        compose.onNodeWithTag("tab:Tab 12").performClick()
        compose.onNodeWithTag("tab:Tab 12").assertIsSelected().assertIsDisplayed()
        compose.onNodeWithTag("session:new_tab").assertDoesNotExist()
        compose.onNodeWithTag("session:drawer").performClick()
        compose.onNodeWithTag("session:more").performClick()
        compose.runOnIdle {
            assertEquals("12", selected)
            assertEquals(1, drawers)
            assertEquals(1, menus)
        }
        compose.onNodeWithTag("tab:Tab 12").performTouchInput { longClick() }
        // The tab's own actions still apply to that tab after scrolling.
        compose.onNodeWithText(context.getString(app.bellterm.R.string.rename_tab)).performClick()
        compose.runOnIdle { assertEquals("12", renamed) }
        compose.onNodeWithTag("tab:Tab 12").performTouchInput { longClick() }
        compose.onNodeWithText(context.getString(app.bellterm.R.string.close_tab)).performClick()
        compose.runOnIdle { assertEquals("12", closed) }
    }

    @Test
    fun floatingHostPickerKeepsWorkspaceAndAgentPositions() {
        val progress = Animatable(0f)
        val current = Node(name = "Dev Studio", address = "studio.local", user = "dev", session = "work", detectedIcon = HostIcon.Arch)
        val hosts = listOf(
            current,
            Node(name = "Home Box", address = "home.local", user = "alex", color = 4, icon = HostIcon.Ubuntu),
            Node(name = "CI Runner", address = "runner.local", user = "build", color = 3, detectedIcon = HostIcon.Debian),
        )
        val view = ShellView.parse(
            """
            {
              "workspaces": [
                {"id":"w1","number":1,"label":"bellterm","active_tab":"t","branch":"main","focused":true,"status":"working"},
                {"id":"w2","number":2,"label":"dotfiles","active_tab":"t2","branch":"main","status":"idle"}
              ],
              "agents": [{"pane":"p","workspace":"w1","tab":"t","name":"Codex","status":"idle"}]
            }
            """.trimIndent(),
        )
        compose.setContent {
            TerminalChromeTheme(TerminalSchemes.byId("bellterm-dark", dark = true)) {
                SessionDrawer(
                    hostPickerProgress = progress,
                    node = current, view = view, state = Connection.State.Connected("test"),
                    onWorkspace = {}, onAgent = {}, onNewWorkspace = {}, onRenameWorkspace = {}, onCloseWorkspace = {},
                    hosts = hosts, onHost = {}, machines = listOf(Machine("ML Lab", "dev@gpu.local", "default")), onMachine = {},
                )
            }
        }
        fun positions() = listOf(
            compose.onNodeWithTag("workspace:bellterm").fetchSemanticsNode().boundsInRoot,
            compose.onNodeWithText("Codex").fetchSemanticsNode().boundsInRoot,
        )
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "theme-regressions").apply { mkdirs() }
        val before = positions()
        device.takeScreenshot(File(folder, "host-card.png"))
        fun checkTransition(trigger: () -> Unit) {
            compose.mainClock.autoAdvance = false
            try {
                trigger()
                // The popup is a separate window and may attach a few frames later.
                repeat(24) {
                    compose.mainClock.advanceTimeByFrame()
                    compose.waitForIdle()
                    if (progress.value > 0f && progress.value < 1f) {
                        assertEquals(before, positions())
                        return
                    }
                }
                error("No intermediate host picker frame")
            } finally {
                compose.mainClock.autoAdvance = true
            }
        }
        checkTransition { compose.onNodeWithTag("session:host_picker").performClick() }
        compose.onNodeWithTag("machine:Dev Studio").assertIsSelected()
        assertEquals(1f, progress.value)
        compose.onNodeWithTag("machine:Home Box").assertIsDisplayed()
        assertEquals(before, positions())
        device.takeScreenshot(File(folder, "host-picker.png"))
        checkTransition { device.pressBack() }
        compose.onNodeWithTag("session:host_list").assertDoesNotExist()
        assertEquals(0f, progress.value)
        assertEquals(before, positions())
    }

    @Test
    fun hostPickerScrollsToDiscoveredMachinesOnANarrowScreen() {
        val hosts = List(30) { Node(name = "Host $it", address = "host-$it.invalid", user = "dev") }
        val machine = Machine("Build server", "builder", "work")
        var selected: Machine? = null
        compose.setContent {
            BelltermTheme(dark = true) {
                SessionDrawer(
                    node = hosts.first(), view = null, state = Connection.State.Connecting,
                    onWorkspace = {}, onAgent = {}, onNewWorkspace = {}, onRenameWorkspace = {}, onCloseWorkspace = {},
                    hosts = hosts, onHost = { error("Unexpected host switch") },
                    machines = listOf(machine), onMachine = { selected = it },
                    modifier = Modifier.width(320.dp),
                )
            }
        }
        compose.onNodeWithTag("session:host_picker").performClick()
        compose.onNodeWithTag("machine:Host 0").assertIsSelected().assertIsDisplayed()
        val target = "machine:${machine.label}"
        compose.onNodeWithTag("session:host_list").performScrollToNode(hasTestTag(target))
        compose.onNodeWithTag(target).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(machine, selected) }
        compose.onNodeWithTag("session:host_list").assertDoesNotExist()
        compose.onNodeWithTag("session:host_picker").assertIsDisplayed()
    }

    @Test
    fun sessionControlsAndCanvasFollowTheTerminalScheme() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as BelltermApp
        val device = UiDevice.getInstance(instrumentation)
        val original = app.settings.settings.value
        val connection = Connection(Node(name = "Preview", address = "example.invalid", user = "dev"))
        var appDark by mutableStateOf(false)
        try {
            compose.setContent {
                val settings by app.settings.settings.collectAsState()
                BelltermTheme(dark = appDark) {
                    SessionScreen(
                        app, connection, TerminalSchemes.forSettings(settings, systemDark = false),
                        focusPane = null, onLeave = {}, onOpen = {},
                    )
                }
            }
            for (dark in listOf(false, true)) {
                compose.runOnIdle {
                    appDark = dark
                    app.settings.update {
                        it.copy(
                            terminalThemeMode = if (dark) ThemeMode.Light else ThemeMode.Dark,
                            lightScheme = "github-light",
                            darkScheme = "nord",
                        )
                    }
                }
                val terminal = TerminalSchemes.forSettings(app.settings.settings.value, systemDark = false)
                val terminalBackground = (0xff000000 or terminal.background).toInt()
                for (tag in listOf("session:title", "extra_keys", "terminal")) {
                    val pixels = compose.onNodeWithTag(tag).captureToImage().toPixelMap()
                    val actual = pixels[pixels.width - 1, pixels.height / 2].toArgb()
                    assertEquals("appDark=$dark $tag", terminalBackground, actual)
                }
                compose.onNodeWithTag("session:drawer").performClick()
                val drawer = compose.onNodeWithTag("session:drawer_sheet").captureToImage().toPixelMap()
                assertEquals(
                    "appDark=$dark drawer",
                    terminalChromeColorScheme(terminal).surfaceContainerHigh.toArgb(),
                    drawer[1, drawer.height / 2].toArgb(),
                )
                device.pressBack()
                compose.waitForIdle()
            }
        } finally {
            compose.runOnIdle { app.settings.update { original } }
        }
    }
}
