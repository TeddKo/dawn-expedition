package dawn.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dawn.desktop.text.LocalStrings
import kotlin.math.cos
import kotlin.math.sin

private val NAME_WIDTH = 96.dp
private val AMOUNT_WIDTH = 40.dp
private val TIME_WIDTH = 84.dp
private val ROW_HEIGHT_PADDING = 2.dp
private val groupShape = RoundedCornerShape(10.dp)

/** [lines]줄까지 쓰고 넘치면 말줄임하는 글. */
@Composable
private fun Line(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    lines: Int = 1,
) = BasicText(
    text,
    modifier,
    style.copy(color = color, textAlign = align),
    maxLines = lines,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun dimColor(): Color = windowsTextColor().copy(alpha = 0.6f)

/** 경고와 위험만 색을 쓰고 여유는 본문 색. */
@Composable
private fun amountColor(tone: MeterTone): Color =
    if (tone == MeterTone.Good) windowsTextColor() else windowsToneColor(tone)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Hint(
    text: String,
    content: @Composable () -> Unit,
) {
    val colors = LocalWindowsColors.current
    TooltipArea(
        tooltip = {
            Box(
                Modifier
                    .width(240.dp)
                    .background(colors.card, groupShape)
                    .border(1.dp, colors.outline, groupShape)
                    .padding(8.dp),
            ) { BasicText(text, style = WindowsType.caption.copy(color = colors.text)) }
        },
        content = content,
    )
}

/** 고정 너비 칸에 오른쪽으로 붙인 누를 수 있는 값. */
@Composable
private fun Value(
    text: String,
    name: String,
    width: Dp,
    color: Color,
    onClick: (() -> Unit)?,
) {
    val press =
        if (onClick == null) {
            Modifier
        } else {
            Modifier
                .focusRing(windowsTextColor())
                .semantics { contentDescription = name }
                .clickable(role = Role.Button, onClick = onClick)
        }
    Line(text, WindowsType.row, color, Modifier.width(width).then(press), TextAlign.End)
}

@Composable
internal fun WindowsLimitRow(
    line: LimitLine,
    clicks: RowClicks?,
) = Hint(line.help) {
    val strings = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = ROW_HEIGHT_PADDING),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Line(line.name, WindowsType.row, windowsTextColor(), Modifier.width(NAME_WIDTH))
        val named =
            Modifier.weight(1f).clearAndSetSemantics {
                contentDescription = line.help
                progressBarRangeInfo = ProgressBarRangeInfo(line.ratio.coerceIn(0f, 1f), 0f..1f)
            }
        WindowsMeter(named, line.ratio.coerceIn(0f, 1f), line.tone, line.mark)
        Value(
            line.amount,
            strings.ratioOf(line.spoken, line.amount),
            AMOUNT_WIDTH,
            amountColor(line.tone),
            clicks?.amount,
        )
        Value(line.time, strings.resetOf(line.spoken, line.time), TIME_WIDTH, dimColor(), clicks?.time)
    }
}

/** 도구를 두 글자 표시로 나타내는 둥근 사각형. 읽어 주는 이름에서는 제외. */
@Composable
internal fun WindowsMark(
    monogram: String,
    size: Dp = 20.dp,
) = Box(
    Modifier
        .size(size)
        .background(windowsTextColor().copy(alpha = 0.12f), RoundedCornerShape(size / 3))
        .clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
) { BasicText(monogram, style = WindowsType.mark.copy(color = windowsTextColor())) }

@Composable
private fun Ring(
    line: LimitLine,
    monogram: String,
) {
    val color = windowsToneColor(line.tone)
    val text = windowsTextColor()
    val named =
        Modifier.clearAndSetSemantics {
            contentDescription = line.help
            progressBarRangeInfo = ProgressBarRangeInfo(line.ratio.coerceIn(0f, 1f), 0f..1f)
        }
    Box(
        named.size(32.dp).drawBehind {
            val width = 3.dp.toPx()
            val inner = Size(size.width - width, size.height - width)
            val corner = Offset(width / 2, width / 2)
            drawArc(text.copy(alpha = 0.15f), 0f, 360f, false, corner, inner, style = Stroke(width))
            val sweep = 360f * line.ratio.coerceIn(0f, 1f)
            drawArc(color, -90f, sweep, false, corner, inner, style = Stroke(width, cap = StrokeCap.Round))
            line.mark?.let {
                val angle = Math.toRadians(360.0 * it - 90)
                val radius = inner.width / 2
                val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val from = center + direction * (radius - width)
                drawLine(text, from, center + direction * (radius + width / 2), 2.dp.toPx())
            }
        },
        contentAlignment = Alignment.Center,
    ) { BasicText(monogram, style = WindowsType.mark.copy(color = text)) }
}

@Composable
internal fun WindowsRingRow(
    line: LimitLine,
    subtitle: String,
    monogram: String,
    dim: Boolean,
    clicks: RowClicks,
) = Hint(line.help) {
    val strings = LocalStrings.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = ROW_HEIGHT_PADDING),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dim) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) { WindowsMark(monogram, 18.dp) }
            Line(line.name, WindowsType.body, dimColor())
            Line(subtitle, WindowsType.caption, dimColor(), Modifier.weight(1f))
            Value(line.time, strings.resetOf(line.spoken, line.time), TIME_WIDTH, dimColor(), clicks.time)
        } else {
            Ring(line, monogram)
            Column(Modifier.weight(1f)) {
                Line(line.name, WindowsType.body, windowsTextColor())
                Line(subtitle, WindowsType.caption, dimColor())
            }
            Column(horizontalAlignment = Alignment.End) {
                val amount = strings.ratioOf(line.spoken, line.amount)
                Value(line.amount, amount, TIME_WIDTH, amountColor(line.tone), clicks.amount)
                Value(line.time, strings.resetOf(line.spoken, line.time), TIME_WIDTH, dimColor(), clicks.time)
            }
        }
    }
}

/** 줄을 세로로 쌓고 [lines]면 줄 사이에 가는 선을 긋는 배치. */
@Composable
private fun Rows(
    lines: Boolean,
    color: Color,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val breaks = remember { mutableListOf<Int>() }
    val drawn =
        modifier.drawBehind {
            breaks.forEach { drawLine(color, Offset(0f, it.toFloat()), Offset(size.width, it.toFloat()), 1f) }
        }
    Layout(content, drawn) { measurables, constraints ->
        val gap = (if (lines) 15.dp else 6.dp).roundToPx()
        val loose = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
        val placed = measurables.map { it.measure(loose) }
        val height = placed.sumOf { it.height } + gap * (placed.size - 1).coerceAtLeast(0)
        breaks.clear()
        layout(constraints.maxWidth, height) {
            var y = 0
            placed.forEachIndexed { index, row ->
                if (lines && index > 0) breaks += y - gap / 2
                row.place(0, y)
                y += row.height + gap
            }
        }
    }
}

@Composable
internal fun WindowsGroup(
    title: String,
    monogram: String,
    style: GroupStyle,
    content: @Composable () -> Unit,
) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val colors = LocalWindowsColors.current
    if (title.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val plain = style == GroupStyle.Plain
            val font = if (plain) WindowsType.caption else WindowsType.header
            Line(title, font, if (plain) dimColor() else colors.text, Modifier.weight(1f))
            if (monogram.isNotEmpty()) WindowsMark(monogram)
        }
    }
    val frame =
        if (style == GroupStyle.Plain) {
            Modifier.padding(horizontal = 4.dp)
        } else {
            Modifier.background(colors.card, groupShape).padding(horizontal = 10.dp, vertical = 8.dp)
        }
    Rows(style == GroupStyle.List, colors.outline.copy(alpha = 0.3f), frame.fillMaxWidth(), content)
}

@Composable
internal fun WindowsStatusLine(text: String) =
    Hint(text) { Line(text, WindowsType.caption, dimColor(), Modifier.fillMaxWidth(), lines = 2) }

@Composable
internal fun WindowsValueRow(
    name: String,
    value: String,
) = Row(
    Modifier.fillMaxWidth().padding(vertical = ROW_HEIGHT_PADDING),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Line(name, WindowsType.row, windowsTextColor(), Modifier.weight(1f))
    Line(value, WindowsType.row, dimColor())
}

@Composable
internal fun WindowsNote(
    text: String,
    monogram: String,
    button: String,
    onClick: () -> Unit,
) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (monogram.isNotEmpty()) WindowsMark(monogram)
    BasicText(text, Modifier.weight(1f), WindowsType.caption.copy(color = dimColor()))
    if (button.isNotEmpty()) {
        WindowsButton(onClick) { WindowsText(button, WindowsType.caption) }
    }
}

@Composable
internal fun WindowsNavRow(
    monogram: String,
    title: String,
    caption: String,
    picture: ImageBitmap?,
    onClick: () -> Unit,
) = Row(
    Modifier.fillMaxWidth().focusRing(windowsTextColor()).clickable(role = Role.Button, onClick = onClick),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (picture == null) WindowsMark(monogram, 28.dp) else WindowsPicture(picture)
    Column(Modifier.weight(1f)) {
        Line(title, WindowsType.body, windowsTextColor())
        Line(caption, WindowsType.caption, dimColor())
    }
    BasicText("›", Modifier.clearAndSetSemantics {}, WindowsType.title.copy(color = dimColor()))
}

@Composable
internal fun WindowsTabs(
    label: String,
    options: List<String>,
    icons: List<AppIcon>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = LocalWindowsColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .arrowKeys { onSelect((selected + it).coerceIn(options.indices)) }
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val on = index == selected
            val tint = if (on) colors.accent else dimColor()
            Column(
                Modifier
                    .weight(1f)
                    .focusRing(colors.text)
                    .background(if (on) colors.card else Color.Transparent, groupShape)
                    .selectable(on, role = Role.Tab) { onSelect(index) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Image(icons[index].line, null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(tint))
                BasicText(option, style = WindowsType.caption.copy(color = tint))
            }
        }
    }
}

@Composable
internal fun WindowsFooter(
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
) {
    val line = LocalWindowsColors.current.outline.copy(alpha = 0.3f)
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(line, Offset.Zero, Offset(size.width, 0f), 1f) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { leading() }
        trailing()
    }
}
