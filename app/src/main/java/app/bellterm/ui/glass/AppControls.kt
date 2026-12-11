package app.bellterm.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.bellterm.R
import io.github.suqi8.coui.kmp.blur.BlendColorEntry
import io.github.suqi8.coui.kmp.blur.BlurColors
import io.github.suqi8.coui.kmp.blur.ProgressiveBlur
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.layerBackdrop
import io.github.suqi8.coui.kmp.blur.progressiveTextureBlur
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A screen on the ambient background: content scrolls under a floating top bar
 * that blurs it progressively, and an optional floating [bottomBar] sits above
 * the navigation bar. [content] gets the padding that clears both.
 */
@Composable
fun GlassScreen(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    large: Boolean = false,
    titleAccessory: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val background = MaterialTheme.colorScheme.background
    val blur = isRuntimeShaderSupported()
    val density = LocalDensity.current
    val page = rememberLayerBackdrop()
    var barHeight by remember { mutableIntStateOf(0) }
    var bottomHeight by remember { mutableIntStateOf(0) }
    val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().let { if (blur) it.layerBackdrop(page) else it }.background(background)) {
            content(
                PaddingValues(
                    top = with(density) { barHeight.toDp() } + 4.dp,
                    bottom = if (bottomBar != null) with(density) { bottomHeight.toDp() } + navigation + 28.dp else navigation + 24.dp,
                ),
            )
        }
        GlassTopBar(
            title = title,
            subtitle = subtitle,
            onBack = onBack,
            large = large,
            titleAccessory = titleAccessory,
            actions = actions,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { barHeight = it.height }
                .let {
                    if (blur) {
                        it.progressiveTextureBlur(
                            backdrop = page,
                            shape = RectangleShape,
                            blurRadius = 18f,
                            gradient = ProgressiveBlur.Top.copy(startFraction = 0.55f, endFraction = 1f),
                            colors = BlurColors(blendColors = listOf(BlendColorEntry(background.copy(alpha = 0.55f)))),
                        )
                    } else {
                        it.background(background.copy(alpha = 0.96f))
                    }
                },
        )
        if (bottomBar != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
                    .onSizeChanged { bottomHeight = it.height },
            ) {
                bottomBar()
            }
        }
        snackbar?.let { AppSnackbarHost(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = with(density) { bottomHeight.toDp() })) }
    }
}

/** Small bottom banners; explicit close and a downward drag both release showSnackbar's waiter. */
@Composable
fun AppSnackbarHost(
    state: SnackbarHostState,
    modifier: Modifier = Modifier,
    onUserDismiss: (SnackbarData) -> Unit = {},
) {
    val currentOnDismiss by rememberUpdatedState(onUserDismiss)
    val scheme = MaterialTheme.colorScheme
    SnackbarHost(state, modifier) { data ->
        key(data) {
            val scope = rememberCoroutineScope()
            val density = LocalDensity.current
            var offset by remember { mutableFloatStateOf(0f) }
            var height by remember { mutableIntStateOf(0) }
            var returning by remember { mutableStateOf<Job?>(null) }
            val threshold = maxOf(with(density) { 32.dp.toPx() }, minOf(height * 0.6f, with(density) { 64.dp.toPx() }))
            fun dismissMessage() {
                if (state.currentSnackbarData !== data) return
                currentOnDismiss(data)
                data.dismiss()
            }
            fun snapBack() {
                returning?.cancel()
                returning = scope.launch {
                    animate(initialValue = offset, targetValue = 0f, animationSpec = spring()) { value, _ -> offset = value }
                }
            }
            Snackbar(
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .graphicsLayer { translationY = offset }
                    .onSizeChanged { height = it.height }
                    .semantics { dismiss { dismissMessage(); true } }
                    .pointerInput(data, threshold) {
                        detectVerticalDragGestures(
                            onDragStart = { returning?.cancel() },
                            onDragEnd = { if (offset >= threshold) dismissMessage() else snapBack() },
                            onDragCancel = { snapBack() },
                        ) { change, amount ->
                            change.consume()
                            offset = (offset + amount).coerceAtLeast(0f)
                        }
                    },
                shape = RoundedCornerShape(14.dp),
                containerColor = scheme.surfaceContainerHighest,
                contentColor = scheme.onSurface,
                action = data.visuals.actionLabel?.let { label ->
                    {
                        TextButton(onClick = { if (state.currentSnackbarData === data) data.performAction() }, modifier = Modifier.widthIn(max = 96.dp)) {
                            Text(label, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                dismissAction = {
                    IconButton(onClick = { dismissMessage() }) {
                        Icon(
                            Icons.Default.Close,
                            stringResource(R.string.dismiss_notification),
                            modifier = Modifier.size(18.dp),
                            tint = scheme.onSurface,
                        )
                    }
                },
            ) {
                Text(data.visuals.message, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun GlassTopBar(
    title: String,
    subtitle: String?,
    onBack: (() -> Unit)?,
    large: Boolean,
    titleAccessory: (@Composable () -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = if (onBack != null) 12.dp else 24.dp, end = 12.dp, top = 8.dp, bottom = 14.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        onBack?.let {
            ToolbarAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = it, modifier = Modifier.testTag("back"))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null || titleAccessory != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    subtitle?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    titleAccessory?.invoke()
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
internal fun ToolbarAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(size)
            .pressScale(interaction, 0.85f)
            .clip(CircleShape)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, modifier = Modifier.size(size * 0.5f), tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** Primary app actions use the application palette's tonal fill. */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val (fill, content) = when {
        destructive -> scheme.errorContainer to scheme.onErrorContainer
        primary -> scheme.primaryContainer to scheme.onPrimaryContainer
        else -> scheme.surfaceContainerHighest to scheme.onSurface
    }
    Row(
        modifier
            .heightIn(min = 48.dp)
            .pressScale(interaction, 0.96f)
            .clip(MaterialTheme.shapes.small)
            .background(if (enabled) fill else fill.copy(alpha = 0.4f))
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        val color = if (enabled) content else content.copy(alpha = 0.4f)
        icon?.let { Icon(it, null, tint = color, modifier = Modifier.size(20.dp)) }
        Text(text, color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A segmented control with a sliding tonal selection. */
@Composable
fun AppSegmentedControl(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest)
            .padding(3.dp),
    ) {
        val width = maxWidth / options.size.coerceAtLeast(1)
        val offset by animateDpAsState(width * selected, spring(dampingRatio = 0.7f, stiffness = 500f), label = "thumb")
        Box(
            Modifier
                .offset(x = offset)
                .width(width)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(scheme.primaryContainer),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selected
                val color by animateColorAsState(
                    if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    label = "segment",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .semantics { this.selected = isSelected }
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(index) }
                        .testTag("segment:$label"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = color,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
}

/** A solid panel for application lists and groups of controls. */
@Composable
internal fun Modifier.appPanel() = clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerLow)

@Composable
internal fun AppGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .appPanel(),
        content = content,
    )
}

/** A hairline between the rows of an [AppGroup], inset past their leading content. */
@Composable
fun AppDivider(start: Dp = 16.dp) {
    HorizontalDivider(
        Modifier.padding(start = start, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
    )
}

/** A section caption above a group of controls. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.Medium,
        modifier = modifier.fillMaxWidth().padding(start = 32.dp, end = 24.dp, top = 22.dp, bottom = 8.dp),
    )
}

/** A small rounded tile with an icon, leading a row as system settings do. */
@Composable
fun IconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    background: Color = MaterialTheme.colorScheme.primaryContainer,
) {
    Box(
        modifier
            .size(34.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun appTextFieldColors(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    val fill = scheme.surfaceVariant
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = fill,
        unfocusedContainerColor = fill,
        disabledContainerColor = fill,
        errorContainerColor = scheme.error.copy(alpha = 0.06f),
        unfocusedBorderColor = scheme.outlineVariant,
        focusedBorderColor = scheme.primary,
    )
}

/** An [OutlinedTextField] using the application surface and focus colours. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = MaterialTheme.shapes.small,
        colors = appTextFieldColors(),
    )
}

val MenuShape = RoundedCornerShape(22.dp)

/** One action in a [GlassMenu]; [destructive] ones are drawn in the error colour. */
@Composable
internal fun AppMenuItem(
    label: String,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    AppMenuItem(label, icon?.let { rememberVectorPainter(it) }, enabled, destructive, onClick)
}

@Composable
internal fun AppMenuItem(
    label: String,
    icon: Painter?,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val contentColor = if (enabled) color else color.copy(alpha = 0.38f)
    DropdownMenuItem(
        text = { Text(label, color = contentColor) },
        leadingIcon = icon?.let { { Icon(it, null, tint = contentColor, modifier = Modifier.size(20.dp)) } },
        enabled = enabled,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 18.dp),
    )
}

@Composable
internal fun AppMenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** A small tinted label: a route, a certificate, a status. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, dot: Boolean = false) {
    Row(
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot) Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An [AlertDialog] using the same surface as the application's menus. */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        // A dialog is its own window, outside the root that exposes test tags.
        text = text?.let { { Box(Modifier.semantics { testTagsAsResourceId = true }) { it() } } },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
    )
}
