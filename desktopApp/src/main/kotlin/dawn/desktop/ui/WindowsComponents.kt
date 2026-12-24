package dawn.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dawn.desktop.text.LocalStrings
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal class WindowsColors(
    val background: Color,
    val text: Color,
    val outline: Color,
    val accent: Color,
    val onAccent: Color,
    val card: Color,
    val good: Color,
    val warning: Color,
    val critical: Color,
)

private val lightColors =
    WindowsColors(
        background = Color(0xFFF3F3F3),
        text = Color(0xFF1A1A1A),
        outline = Color(0xFF868686),
        accent = Color(0xFF005FB8),
        onAccent = Color.White,
        card = Color.White,
        good = Color(0xFF0F7B0F),
        warning = Color(0xFF9D5D00),
        critical = Color(0xFFC42B1C),
    )

private val darkColors =
    WindowsColors(
        background = Color(0xFF202020),
        text = Color.White,
        outline = Color(0xFF9A9A9A),
        accent = Color(0xFF60CDFF),
        onAccent = Color.Black,
        card = Color(0xFF2B2B2B),
        good = Color(0xFF6CCB5F),
        warning = Color(0xFFFCE100),
        critical = Color(0xFFFF99A4),
    )

internal val LocalWindowsColors = staticCompositionLocalOf { lightColors }

internal object WindowsType {
    val title = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 14.sp)
    val caption = TextStyle(fontSize = 12.sp)
    val header = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    val row = TextStyle(fontSize = 13.sp, fontFeatureSettings = "tnum")
    val mark = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun WindowsTheme(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = if (dark) darkColors else lightColors
    CompositionLocalProvider(LocalWindowsColors provides colors, LocalIndication provides PointerIndication) {
        Box(Modifier.fillMaxSize().background(colors.background)) { content() }
    }
}

/** 마우스를 올리거나 누르는 동안 글자색을 옅게 덮는 반응. */
private object PointerIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PointerNode(interactionSource)

    override fun hashCode() = 0

    override fun equals(other: Any?) = other === this
}

private class PointerNode(
    private val source: InteractionSource,
) : Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode {
    private var hovers = 0
    private var presses = 0

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is HoverInteraction.Enter -> hovers++
                    is HoverInteraction.Exit -> hovers--
                    is PressInteraction.Press -> presses++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presses--
                }
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val alpha =
            if (presses > 0) {
                0.14f
            } else if (hovers > 0) {
                0.06f
            } else {
                0f
            }
        if (alpha > 0f) drawRect(currentValueOf(LocalWindowsColors).text, alpha = alpha)
    }
}

@Composable
internal fun WindowsText(
    text: String,
    style: TextStyle,
) = BasicText(text, style = style.copy(color = LocalWindowsColors.current.text))

@Composable
internal fun WindowsCaption(text: String) =
    BasicText(
        text,
        style = WindowsType.caption.copy(color = LocalWindowsColors.current.text.copy(alpha = 0.65f)),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )

@Composable
internal fun windowsTextColor(): Color = LocalWindowsColors.current.text

@Composable
internal fun windowsToneColor(tone: MeterTone): Color =
    when (tone) {
        MeterTone.Good -> LocalWindowsColors.current.good
        MeterTone.Warning -> LocalWindowsColors.current.warning
        MeterTone.Critical -> LocalWindowsColors.current.critical
    }

/** 여러 줄로 넘어가는 작은 설명. */
@Composable
internal fun WindowsWrapped(text: String) =
    BasicText(text, style = WindowsType.caption.copy(color = LocalWindowsColors.current.text.copy(alpha = 0.65f)))

@Composable
internal fun WindowsQuietText(
    text: String,
    modifier: Modifier,
) {
    val color = LocalWindowsColors.current.text
    BasicText(text, Modifier.focusRing(color).then(modifier), WindowsType.body.copy(color = color.copy(alpha = 0.65f)))
}

@Composable
internal fun WindowsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWindowsColors.current
    Canvas(
        modifier
            .size(
                40.dp,
                20.dp,
            ).focusRing(LocalWindowsColors.current.text)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        val radius = size.height / 2
        val corner = CornerRadius(radius)
        if (checked) {
            drawRoundRect(colors.accent, cornerRadius = corner)
            drawCircle(colors.onAccent, 6.dp.toPx(), Offset(size.width - radius, radius))
        } else {
            val line = 1.dp.toPx()
            val inner = Size(size.width - line, size.height - line)
            drawRoundRect(colors.outline, Offset(line / 2, line / 2), inner, corner, Stroke(line))
            drawCircle(colors.outline, 6.dp.toPx(), Offset(radius, radius))
        }
    }
}

private val controlShape = RoundedCornerShape(4.dp)

@Composable
internal fun WindowsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = LocalWindowsColors.current
    Box(
        modifier
            .focusRing(LocalWindowsColors.current.text)
            .alpha(if (enabled) 1f else 0.4f)
            .background(colors.card, controlShape)
            .border(1.dp, colors.outline, controlShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 24칸 격자에 선으로 그린 단추 그림. */
private val iconLines =
    AppIcon.entries.associateWith { icon ->
        val path =
            when (icon) {
                AppIcon.Back -> {
                    "M15 5L8 12L15 19"
                }

                AppIcon.Settings -> {
                    "M12 9A3 3 0 1 0 12.1 9ZM10 3H14L14.5 6L17 5L20 9L17.5 11V13L20 15L17 19L14.5 18L14 21" +
                        "H10L9.5 18L7 19L4 15L6.5 13V11L4 9L7 5L9.5 6Z"
                }

                AppIcon.Copy -> {
                    "M9 9H20V20H9ZM5 15V4H16"
                }

                AppIcon.Display -> {
                    "M3 5H21V19H3ZM3 9H21"
                }

                AppIcon.Alerts -> {
                    "M6 17V10A6 6 0 0 1 18 10V17M4 17H20M10 20H14"
                }

                AppIcon.Advanced -> {
                    "M3 5H21V19H3ZM7 10L10 12.5L7 15M12 15H17"
                }

                AppIcon.Usage -> {
                    "M4 18A9 9 0 1 1 20 18M12 14L16 9"
                }

                AppIcon.Team -> {
                    "M9 11A3.5 3.5 0 1 0 8.9 11M3 20C3 13 15 13 15 20M16 5A3 3 0 0 1 16 11M17 14C20 15 21 17 21 20"
                }

                AppIcon.Bag -> {
                    "M6 8H18L20 21H4ZM9 10V6A3 3 0 0 1 15 6V10"
                }

                AppIcon.Village -> {
                    "M3 11L12 4L21 11M6 9V20H18V9M10 20V14H14V20"
                }

                AppIcon.Quest -> {
                    "M3 6L9 4L15 6L21 4V18L15 20L9 18L3 20ZM9 4V18M15 6V20"
                }
            }
        ImageVector
            .Builder(icon.name, 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
            ).build()
    }

internal val AppIcon.line get() = iconLines.getValue(this)

@Composable
internal fun WindowsIconButton(
    icon: AppIcon,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) = WindowsButton(onClick, Modifier.semantics { contentDescription = label }, enabled) {
    Image(
        icon.line,
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        colorFilter = ColorFilter.tint(LocalWindowsColors.current.text),
    )
}

@Composable
internal fun WindowsCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    style: TextStyle = WindowsType.body,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWindowsColors.current
    Row(
        modifier
            .focusRing(
                LocalWindowsColors.current.text,
            ).toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val corner = CornerRadius(3.dp.toPx())
            if (checked) {
                drawRoundRect(colors.accent, cornerRadius = corner)
                val tick =
                    Path().apply {
                        moveTo(size.width * 0.22f, size.height * 0.52f)
                        lineTo(size.width * 0.42f, size.height * 0.72f)
                        lineTo(size.width * 0.78f, size.height * 0.3f)
                    }
                drawPath(tick, colors.onAccent, style = Stroke(2.dp.toPx()))
            } else {
                drawRoundRect(colors.outline, cornerRadius = corner, style = Stroke(1.dp.toPx()))
            }
        }
        WindowsText(label, style)
    }
}

@Composable
internal fun WindowsSegmented(
    modifier: Modifier,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = LocalWindowsColors.current
    Row(
        modifier
            .fillMaxWidth()
            .arrowKeys { onSelect((selected + it).coerceIn(options.indices)) }
            .selectableGroup()
            .border(1.dp, colors.outline, controlShape),
    ) {
        options.forEachIndexed { index, option ->
            val on = index == selected
            Box(
                Modifier
                    .weight(1f)
                    .focusRing(LocalWindowsColors.current.text)
                    .background(if (on) colors.accent else Color.Transparent, controlShape)
                    .selectable(on, role = Role.Tab) { onSelect(index) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(option, style = WindowsType.body.copy(color = if (on) colors.onAccent else colors.text))
            }
        }
    }
}

@Composable
internal fun WindowsSlider(
    modifier: Modifier,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
) {
    val colors = LocalWindowsColors.current
    val change by rememberUpdatedState(onValueChange)
    val span = range.endInclusive - range.start
    val stops = if (steps > 0) steps + 1 else 0

    fun snapped(fraction: Float): Float {
        val inside = fraction.coerceIn(0f, 1f)
        val stepped = if (stops > 0) (inside * stops).roundToInt() / stops.toFloat() else inside
        return range.start + stepped * span
    }
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
    val step = if (stops > 0) 1f / stops else 0.01f
    Canvas(
        modifier
            .fillMaxWidth()
            .height(24.dp)
            .focusRing(LocalWindowsColors.current.text)
            .arrowKeys { change(snapped(fraction + it * step)) }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, range, steps)
                setProgress { target ->
                    change(snapped((target - range.start) / span))
                    true
                }
            }.focusable()
            .pointerInput(range, steps) {
                detectTapGestures { change(snapped(fractionAt(it.x, size.width, THUMB.toPx()))) }
            }.pointerInput(range, steps) {
                detectHorizontalDragGestures { event, _ ->
                    change(snapped(fractionAt(event.position.x, size.width, THUMB.toPx())))
                }
            },
    ) {
        val radius = THUMB.toPx()
        val x = radius + (size.width - 2 * radius) * fraction
        val y = size.height / 2
        val line = 4.dp.toPx()
        drawLine(colors.outline, Offset(radius, y), Offset(size.width - radius, y), line, StrokeCap.Round)
        drawLine(colors.accent, Offset(radius, y), Offset(x, y), line, StrokeCap.Round)
        drawCircle(colors.accent, radius, Offset(x, y))
    }
}

private val THUMB = 8.dp

private fun fractionAt(
    x: Float,
    width: Int,
    radius: Float,
): Float = (x - radius) / (width - 2 * radius)

@Composable
internal fun <T> WindowsMenuPicker(
    modifier: Modifier,
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors = LocalWindowsColors.current
    var open by remember { mutableStateOf(false) }
    Box {
        WindowsButton({ open = true }, modifier) { WindowsText("${optionLabel(selected)}  ▾", WindowsType.body) }
        if (open) {
            WindowsMenu({ open = false }) {
                options.forEach { option ->
                    val tick = if (option == selected) "✓ " else ""
                    WindowsMenuItem(tick + optionLabel(option), option == selected) {
                        open = false
                        onSelect(option)
                    }
                }
            }
        }
    }
}

@Composable
private fun WindowsMenu(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalWindowsColors.current
    Popup(
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
        onKeyEvent = { event ->
            val escape = event.key == Key.Escape && event.type == KeyEventType.KeyDown
            if (escape) onDismiss()
            escape
        },
    ) {
        Column(
            Modifier
                .trackKeyboard(LocalKeyboardUsed.current)
                .width(IntrinsicSize.Max)
                .background(colors.card, controlShape)
                .border(1.dp, colors.outline, controlShape)
                .padding(4.dp),
        ) { content() }
    }
}

@Composable
private fun WindowsMenuItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) = Box(
    Modifier
        .fillMaxWidth()
        .focusRing(LocalWindowsColors.current.text)
        .selectable(selected, role = Role.DropdownList, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp),
) { WindowsText(text, WindowsType.body) }

@Composable
internal fun WindowsMenuButton(
    icon: AppIcon,
    label: String,
    items: List<String>,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        WindowsIconButton(icon, label, { open = true })
        if (open) {
            WindowsMenu({ open = false }) {
                items.forEachIndexed { index, item ->
                    WindowsMenuItem(item, selected = false) {
                        open = false
                        onSelect(index)
                    }
                }
            }
        }
    }
}

@Composable
internal fun WindowsTextField(
    state: TextFieldState,
    modifier: Modifier,
) {
    val colors = LocalWindowsColors.current
    BasicTextField(
        state = state,
        modifier =
            modifier
                .focusRing(LocalWindowsColors.current.text)
                .background(colors.card, controlShape)
                .border(1.dp, colors.outline, controlShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        textStyle = WindowsType.body.copy(color = colors.text),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colors.text),
    )
}

@Composable
internal fun WindowsMeter(
    modifier: Modifier,
    ratio: Float,
    tone: MeterTone,
    mark: Float?,
) {
    val colors = LocalWindowsColors.current
    val color =
        when (tone) {
            MeterTone.Good -> colors.good
            MeterTone.Warning -> colors.warning
            MeterTone.Critical -> colors.critical
        }
    Canvas(modifier.height(8.dp)) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(colors.outline.copy(alpha = 0.3f), cornerRadius = corner)
        drawRoundRect(color, size = Size(size.width * ratio, size.height), cornerRadius = corner)
        if (mark != null) drawMark(mark, colors.text)
    }
}

/** 왼쪽의 뒤로 단추와 가운데 제목. */
@Composable
internal fun WindowsTitleBar(
    title: String,
    onBack: (() -> Unit)?,
) = Box(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
) {
    if (onBack != null) {
        Box(
            Modifier.align(Alignment.CenterStart),
        ) { WindowsIconButton(AppIcon.Back, LocalStrings.current.back, onBack) }
    }
    // 긴 제목이 뒤로 단추를 덮지 않도록 양옆을 비움.
    Box(Modifier.padding(horizontal = 44.dp, vertical = 4.dp)) { WindowsText(title, WindowsType.header) }
}
