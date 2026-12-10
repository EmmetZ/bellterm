package app.bellterm.ui.glass

import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassMenuPositionTest {
    private val window = IntSize(400, 800)
    private val popup = IntSize(248, 168) // 200 x 120 surface, with 24px around it.

    @Test
    fun opensBelowTheAnchorWithTheRequestedGap() {
        var origin = TransformOrigin.Center
        val provider = GlassMenuPositionProvider(IntOffset(0, 4), 24, 48) { origin = it }
        val position = provider.calculatePosition(IntRect(100, 100, 140, 140), window, LayoutDirection.Ltr, popup)
        assertEquals(IntOffset(76, 120), position)
        // The animation pivot stays at the anchor, inside the padded window.
        assertEquals(44f / 248, origin.pivotFractionX, 0.0001f)
        assertEquals(24f / 168, origin.pivotFractionY, 0.0001f)
    }

    @Test
    fun opensAboveAnAnchorNearTheBottom() {
        val provider = GlassMenuPositionProvider(IntOffset(0, 4), 24, 48)
        val position = provider.calculatePosition(IntRect(100, 700, 140, 740), window, LayoutDirection.Ltr, popup)
        assertEquals(IntOffset(76, 552), position)
        assertEquals(700 - 4, position.y + popup.height - 24)
    }

    @Test
    fun mirrorsHorizontalAlignmentAndOffsetInRtl() {
        val provider = GlassMenuPositionProvider(IntOffset(12, 4), 24, 48)
        val position = provider.calculatePosition(IntRect(260, 100, 300, 140), window, LayoutDirection.Rtl, popup)
        assertEquals(300 - 12, position.x + popup.width - 24)
        assertEquals(144, position.y + 24)
    }

    @Test
    fun keepsTheShadowInsideTheWindowAtEveryCorner() {
        val provider = GlassMenuPositionProvider(IntOffset(0, 4), 24, 48)
        for (direction in LayoutDirection.entries) {
            for (anchor in listOf(IntRect(0, 0, 40, 40), IntRect(360, 0, 400, 40), IntRect(0, 760, 40, 800), IntRect(360, 760, 400, 800))) {
                val position = provider.calculatePosition(anchor, window, direction, popup)
                assertTrue(position.x >= 0 && position.x + popup.width <= window.width)
                assertTrue(position.y >= 0 && position.y + popup.height <= window.height)
            }
        }
    }

    @Test
    fun relaxesVerticalMarginsForATallScrollableMenu() {
        val provider = GlassMenuPositionProvider(IntOffset(0, 4), 24, 48)
        val tall = IntSize(248, 780)
        val position = provider.calculatePosition(IntRect(100, 100, 140, 140), window, LayoutDirection.Ltr, tall)
        assertTrue(position.y >= 0 && position.y + tall.height <= window.height)
    }
}
