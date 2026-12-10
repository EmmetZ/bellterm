package app.bellterm.e2e

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import app.bellterm.ui.glass.GlassMenu
import app.bellterm.ui.glass.GlassMenuSurface
import app.bellterm.ui.theme.BelltermTheme
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MenuUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun shadowRemainsVisibleDuringBothFades() {
        var progress by mutableFloatStateOf(1f)
        var dark by mutableStateOf(false)
        compose.setContent {
            BelltermTheme(dark) {
                Box(Modifier.size(320.dp).background(Color.White), contentAlignment = Alignment.Center) {
                    GlassMenuSurface(
                        progress = { progress },
                        transformOrigin = { TransformOrigin.Center },
                        modifier = Modifier.width(180.dp).testTag("menu-surface"),
                    ) {
                        Box(Modifier.height(80.dp))
                    }
                }
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.getExternalFilesDir(null), "theme-regressions").apply { mkdirs() }
        for (isDark in listOf(false, true)) {
            compose.runOnIdle { dark = isDark }
            for ((frame, fraction) in listOf(0.5f, 1f, 0.5f).withIndex()) {
                compose.runOnIdle { progress = fraction }
                val bounds = compose.onNodeWithTag("menu-surface").fetchSemanticsNode().boundsInRoot
                val image = compose.onRoot().captureToImage()
                val pixels = image.toPixelMap()
                val x = bounds.center.x.roundToInt()
                // Sample just below the visible surface, well within the
                // padded animation layer. The old alpha clip leaves it white.
                val y = (bounds.bottom + with(compose.density) { 2.dp.toPx() }).roundToInt()
                val shadow = pixels[x, y]
                File(folder, "menu-${if (isDark) "dark" else "light"}-$frame.png").outputStream().use {
                    image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                assertTrue("dark=$isDark progress=$fraction shadow must survive the fade: $shadow", shadow.red < 0.995f)
            }
            compose.runOnIdle { progress = 0f }
            val hidden = compose.onRoot().captureToImage().toPixelMap()
            assertEquals(1f, hidden[hidden.width / 2, hidden.height / 2].red, 0f)
        }
    }

    @Test
    fun popupKeepsActionsScrollingAndBackDismissalWorking() {
        var expanded by mutableStateOf(false)
        var selected = -1
        compose.setContent {
            BelltermTheme(dark = false) {
                Box(Modifier.size(320.dp), contentAlignment = Alignment.Center) {
                    Box {
                        Text("Open", Modifier.testTag("open-menu").clickable { expanded = true })
                        GlassMenu(expanded, { expanded = false }, modifier = Modifier.testTag("scrolling-menu")) {
                            repeat(40) { index ->
                                DropdownMenuItem(
                                    text = { Text("Action $index") },
                                    onClick = { selected = index; expanded = false },
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("open-menu").performClick()
        compose.onNodeWithTag("scrolling-menu").performScrollToNode(hasText("Action 39"))
        compose.onNodeWithText("Action 39").performClick()
        compose.runOnIdle { assertEquals(39, selected) }
        compose.onNodeWithTag("scrolling-menu").assertDoesNotExist()
        compose.onNodeWithTag("open-menu").performClick()
        compose.onNodeWithTag("scrolling-menu").assertIsDisplayed()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.waitForIdle()
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithTag("scrolling-menu").assertDoesNotExist()
        compose.onNodeWithTag("open-menu").performClick()
        compose.onNodeWithTag("scrolling-menu").assertIsDisplayed()
        device.waitForIdle()
        device.click(4, device.displayHeight / 2)
        compose.waitForIdle()
        compose.onNodeWithTag("scrolling-menu").assertDoesNotExist()
    }
}
