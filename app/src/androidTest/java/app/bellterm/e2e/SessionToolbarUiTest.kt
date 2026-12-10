package app.bellterm.e2e

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import app.bellterm.BelltermApp
import app.bellterm.core.AgentStatus
import app.bellterm.core.Connection
import app.bellterm.core.Tab
import app.bellterm.data.Node
import app.bellterm.data.ThemeMode
import app.bellterm.ui.glass.ToolbarAction
import app.bellterm.ui.session.SessionScreen
import app.bellterm.ui.session.SessionToolbar
import app.bellterm.ui.theme.BelltermTheme
import app.bellterm.ui.theme.TerminalSchemes
import app.bellterm.ui.theme.terminalChromeColorScheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SessionToolbarUiTest {
    @get:Rule
    val compose = createComposeRule()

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
