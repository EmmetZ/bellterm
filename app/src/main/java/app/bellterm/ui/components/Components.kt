package app.bellterm.ui.components

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.bellterm.BelltermApp
import app.bellterm.data.HostIcon
import app.bellterm.ui.theme.NodeColors

/** The chosen OS symbol, or initials until an icon is available. */
@Composable
fun NodeAvatar(name: String, color: Int, size: Dp = 46.dp, icon: HostIcon? = null) {
    val background = NodeColors.of(color)
    val initials = name.split(' ', '-', '_', '.').filter { it.isNotBlank() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    val shape = RoundedCornerShape(size * 0.34f)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(background)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            val face by produceState<Typeface?>(null) { value = BelltermApp.instance.fonts.symbols() }
            face?.let {
                HostGlyph(icon, it, labelContentColor(background), size * 0.60f)
                return@Box
            }
        }
        Text(
            initials,
            color = labelContentColor(background),
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.38f).sp,
        )
    }
}

// Nerd Font Mono centres symbols in terminal cells. Fit the actual ink to the avatar.
@Composable
private fun HostGlyph(icon: HostIcon, face: Typeface, tint: Color, diameter: Dp) {
    val paint = remember(face, tint) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = face
            textSize = 128f
            color = tint.toArgb()
        }
    }
    val bounds = remember(icon, paint) { Rect().apply { paint.getTextBounds(icon.glyph, 0, icon.glyph.length, this) } }
    Canvas(Modifier.size(diameter).testTag("host_icon:${icon.id}")) {
        val scale = size.minDimension / maxOf(bounds.width(), bounds.height(), 1)
        val canvas = drawContext.canvas.nativeCanvas
        canvas.save()
        canvas.translate(center.x, center.y)
        canvas.scale(scale, scale)
        canvas.drawText(icon.glyph, -bounds.exactCenterX(), -bounds.exactCenterY(), paint)
        canvas.restore()
    }
}

/** One application row with optional detail, leading content, and trailing content. */
@Composable
fun ItemRow(
    title: String,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick, role = Role.Button) else it }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke(this)
        if (chevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** The node colour labels as tappable swatches; the chosen one grows a ring and a check. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NodeColors.all.forEachIndexed { index, color ->
            val chosen = index == selected
            val ring by animateDpAsState(if (chosen) 3.dp else 0.dp, label = "ring")
            Box(
                Modifier
                    .size(36.dp)
                    .testTag("node_color:$index")
                    .clip(CircleShape)
                    .border(ring, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f), CircleShape)
                    .padding(ring + if (chosen) 2.dp else 0.dp)
                    .clip(CircleShape)
                    .background(color)
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) Icon(Icons.Default.Check, null, tint = labelContentColor(color), modifier = Modifier.size(16.dp))
            }
        }
    }
}

// The WCAG luminance crossover for black or white text on a solid colour.
private fun labelContentColor(background: Color): Color = if (background.luminance() > 0.179f) Color.Black else Color.White
