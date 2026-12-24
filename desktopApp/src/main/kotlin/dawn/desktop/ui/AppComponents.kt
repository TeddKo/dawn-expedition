package dawn.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dawn.desktop.text.LocalStrings
import kotlin.math.abs
import kotlin.math.sign

/** 아이콘 단추와 탭에 쓰는 그림의 종류. */
enum class AppIcon { Back, Settings, Copy, Display, Alerts, Advanced, Usage, Team, Bag, Village, Quest }

/** 기력 막대의 색 역할. */
enum class MeterTone { Good, Warning, Critical }

/** 본문 글. [dim]이면 흐린 작은 글. */
@Composable
fun AppText(
    text: String,
    dim: Boolean = false,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> NativeNode(NodeData(NodeKind.Text, text, on = dim))
    UiStyle.Windows -> if (dim) WindowsWrapped(text) else WindowsText(text, WindowsType.body)
}

/** 왼쪽에 이름, 오른쪽에 스위치를 둔 줄. [caption]은 그 아래의 설명. */
@Composable
fun AppSwitch(
    label: String,
    checked: Boolean,
    caption: String = "",
    onCheckedChange: (Boolean) -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(
            NodeData(NodeKind.Switch, label, detail = caption, on = checked),
            { onCheckedChange(it.toBoolean()) },
        )
    }

    UiStyle.Windows -> {
        Column {
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WindowsText(label, WindowsType.body)
                WindowsSwitch(checked, onCheckedChange)
            }
            if (caption.isNotEmpty()) WindowsWrapped(caption)
        }
    }
}

@Composable
fun AppButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> NativeNode(NodeData(NodeKind.Button, label, enabled = enabled), { onClick() })
    UiStyle.Windows -> WindowsButton(onClick, enabled = enabled) { WindowsText(label, WindowsType.body) }
}

/** 채우지 않고 흐린 글자로 보이는 누를 수 있는 값. [help]는 올려 두면 보이는 설명. */
@Composable
fun AppTextButton(
    label: String,
    help: String = "",
    onClick: () -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(NodeData(NodeKind.TextButton, label, help = help), { onClick() })
    }

    UiStyle.Windows -> {
        val named = if (help.isEmpty()) Modifier else Modifier.semantics { contentDescription = help }
        WindowsQuietText(
            label,
            named.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

/** 가로로 나란히 두는 줄. */
@Composable
fun AppRow(content: @Composable () -> Unit) =
    when (LocalUiStyle.current) {
        UiStyle.Mac -> NativeNode(NodeData(NodeKind.Row), content = content)
        UiStyle.Windows -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }

@Composable
fun AppIconButton(
    icon: AppIcon,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(NodeData(NodeKind.Icon, label, text = icon.name, enabled = enabled), { onClick() })
    }

    UiStyle.Windows -> {
        WindowsIconButton(icon, label, onClick, enabled)
    }
}

/** 둘 이상의 항목 중 하나를 고르는 나눔 단추. */
@Composable
fun AppSegmented(
    label: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val named = Modifier.semantics { contentDescription = label }
    when (LocalUiStyle.current) {
        UiStyle.Mac -> {
            NativeNode(
                NodeData(NodeKind.Segmented, label, options = options, selected = selected),
                { onSelect(it.toInt()) },
            )
        }

        UiStyle.Windows -> {
            WindowsSegmented(named, options, selected, onSelect)
        }
    }
}

/** 밀대. [valueText]가 있으면 위에 이름과 값을 한 줄로 표시. */
@Composable
fun AppSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    valueText: String = "",
) {
    val named = Modifier.semantics { contentDescription = label }
    when (LocalUiStyle.current) {
        UiStyle.Mac -> {
            val from = range.start.toDouble()
            val to = range.endInclusive.toDouble()
            NativeNode(
                NodeData(
                    NodeKind.Slider,
                    label,
                    text = valueText,
                    value = value.toDouble(),
                    from = from,
                    to = to,
                    step = if (steps > 0) (to - from) / (steps + 1) else 0.0,
                ),
                { onValueChange(it.toFloat()) },
            )
        }

        UiStyle.Windows -> {
            Column {
                if (valueText.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                        Box(Modifier.weight(1f)) { WindowsText(label, WindowsType.body) }
                        WindowsText(valueText, WindowsType.body)
                    }
                }
                WindowsSlider(named, value, onValueChange, range, steps)
            }
        }
    }
}

/** 왼쪽에 이름, 오른쪽에 목록 단추를 둔 한 줄. */
@Composable
fun <T> AppMenuPicker(
    label: String,
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    caption: String = "",
    onSelect: (T) -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(
            NodeData(
                NodeKind.Menu,
                label,
                detail = caption,
                options = options.map(optionLabel),
                selected = options.indexOf(selected),
            ),
            { index -> options.getOrNull(index.toInt())?.let(onSelect) },
        )
    }

    UiStyle.Windows -> {
        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).clearAndSetSemantics {}) { WindowsText(label, WindowsType.body) }
                WindowsMenuPicker(
                    Modifier.semantics { contentDescription = label },
                    selected,
                    options,
                    optionLabel,
                    onSelect,
                )
            }
            if (caption.isNotEmpty()) WindowsWrapped(caption)
        }
    }
}

@Composable
fun AppTextField(
    state: TextFieldState,
    label: String,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(
            NodeData(NodeKind.Field, label, text = state.text.toString()),
            { state.setTextAndPlaceCursorAtEnd(it) },
        )
    }

    UiStyle.Windows -> {
        WindowsTextField(state, Modifier.fillMaxWidth().semantics { contentDescription = label })
    }
}

internal fun DrawScope.drawMark(
    mark: Float,
    color: Color,
) {
    val x = size.width * mark.coerceIn(0f, 1f)
    drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
}

/** 넘겨 보지 않고 내용 전체를 담는 그림용 틀. [onHeight]는 내용의 픽셀 높이. */
@Composable
fun AppPicture(
    onHeight: (Int) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxWidth().onSizeChanged { onHeight(it.height) }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** 순서 줄의 모양. [Header]는 도구 묶음의 제목, [Switch]는 스위치로 표시 여부를 고르는 줄. */
enum class ReorderStyle { Check, Header, Switch }

/**
 * 끌거나 위아래 화살표로 순서를 바꾸고 표시 여부를 고르는 줄.
 *
 * [name]은 읽어 주는 이름, [title]은 보이는 글.
 * [onStart]는 끌기 한 번이나 화살표 한 번의 시작, [onMove]는 -1 또는 1칸의 이동.
 */
@Composable
fun AppReorderRow(
    name: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onMove: (Int) -> Unit,
    title: String = name,
    style: ReorderStyle = ReorderStyle.Check,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        val order = LocalStrings.current.reorder(name)
        val data = NodeData(NodeKind.Reorder, name, text = title, help = order, on = checked, tone = style.name)
        NativeNode(data, { action ->
            when {
                action == "start" -> onStart()
                action.startsWith("move:") -> onMove(action.removePrefix("move:").toInt())
                else -> onCheckedChange(action.toBoolean())
            }
        })
    }

    UiStyle.Windows -> {
        DragRow(name, title, style, checked, onCheckedChange, onStart, onMove)
    }
}

@Composable
private fun DragRow(
    name: String,
    title: String,
    style: ReorderStyle,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onStart: () -> Unit,
    onMove: (Int) -> Unit,
) {
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    var height by remember { mutableIntStateOf(0) }
    val order = LocalStrings.current.reorder(name)
    val ring = windowsTextColor()
    Row(
        Modifier.fillMaxWidth().onSizeChanged { height = it.height },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            val font = if (style == ReorderStyle.Header) WindowsType.header else WindowsType.body
            if (style == ReorderStyle.Switch) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).clearAndSetSemantics {}) { WindowsText(title, font) }
                    WindowsSwitch(checked, onCheckedChange, Modifier.semantics { contentDescription = name })
                }
            } else {
                WindowsCheckbox(title, checked, onCheckedChange, font, Modifier.semantics { contentDescription = name })
            }
        }
        Box(
            Modifier
                .size(24.dp)
                .focusRing(ring)
                .semantics { contentDescription = order }
                .onKeyEvent { event ->
                    val delta =
                        when (event.key) {
                            Key.DirectionUp -> -1
                            Key.DirectionDown -> 1
                            else -> 0
                        }
                    if (delta != 0 && event.type == KeyEventType.KeyDown) {
                        start()
                        move(delta)
                    }
                    delta != 0
                }.focusable()
                .pointerInput(Unit) {
                    var dragged = 0f
                    detectDragGestures(
                        onDragStart = {
                            dragged = 0f
                            start()
                        },
                    ) { change, amount ->
                        change.consume()
                        dragged += amount.y
                        if (height > 0 && abs(dragged) >= height) {
                            val delta = dragged.sign.toInt()
                            dragged -= delta * height
                            move(delta)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) { WindowsCaption("≡") }
    }
}

/** [rows]의 앞부분만 만들고 끝이 보이면 더 만듦. 만든 수는 [list]마다 유지. */
@Composable
private fun NativeRows(
    rows: AppRows,
    list: LazyListState?,
) {
    var shown by remember(list) { mutableIntStateOf(rows.page) }
    repeat(minOf(shown, rows.count)) { key(rows.key(it)) { rows.row(it) } }
    val left = rows.count - shown
    if (left > 0) {
        NativeNode(NodeData(NodeKind.More, LocalStrings.current.quest.more(left)), { shown += rows.page })
    }
}

/**
 * 고정된 제목 줄과 [header], 넘겨 보는 [content], 고정된 아래 줄로 된 화면 틀.
 *
 * [title]이 비면 제목 줄 없음. 아래 줄은 왼쪽의 [leading]과 오른쪽의 [footer], 그 아래는 화면을 오가는 [nav].
 * [rows]는 [content] 뒤에 이어지며 [list]의 위치를 유지.
 */
@Composable
fun AppScreen(
    title: String = "",
    onBack: (() -> Unit)? = null,
    onUndo: (() -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    leading: @Composable () -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    nav: (@Composable () -> Unit)? = null,
    rows: AppRows? = null,
    list: LazyListState? = null,
    content: @Composable () -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        val strings = LocalStrings.current
        NativeNode(
            NodeData(
                NodeKind.Screen,
                title,
                text = strings.appName,
                detail = strings.undo,
                help = strings.back,
                on = onBack != null,
            ),
            {
                when (it) {
                    "back" -> onBack?.invoke()
                    "undo" -> onUndo?.invoke()
                }
            },
        ) {
            if (header != null) NativeNode(NodeData(NodeKind.Header), content = header)
            content()
            if (rows != null) NativeRows(rows, list)
            if (footer != null || nav != null) {
                NativeNode(NodeData(NodeKind.Footer)) {
                    if (footer != null) {
                        AppRow(leading)
                        footer()
                    }
                    nav?.invoke()
                }
            }
        }
    }

    UiStyle.Windows -> {
        Column(Modifier.fillMaxSize().then(undoKeys(onUndo))) {
            if (title.isNotEmpty()) WindowsTitleBar(title, onBack)
            if (header != null) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { header() }
            }
            if (rows == null) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { content() }
            } else {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    state = list ?: rememberLazyListState(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } }
                    items(rows.count, key = rows.key) { rows.row(it) }
                }
            }
            if (footer != null) WindowsFooter(leading, footer)
            if (nav != null) Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) { nav() }
        }
    }
}

/** Cmd+Z와 Ctrl+Z를 받는 키 처리. 화면이 열리면 초점을 가져와 누른 것이 없어도 동작. */
@Composable
private fun undoKeys(onUndo: (() -> Unit)?): Modifier {
    if (onUndo == null) return Modifier
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    return Modifier
        .onKeyEvent { event ->
            val undo = event.key == Key.Z && (event.isMetaPressed || event.isCtrlPressed)
            if (undo && event.type == KeyEventType.KeyDown) onUndo()
            undo
        }.focusRequester(focus)
        .focusable()
}

/** 왼쪽과 오른쪽 화살표를 -1과 1로 바꾸는 키 처리. */
internal fun Modifier.arrowKeys(move: (Int) -> Unit): Modifier =
    onKeyEvent { event ->
        val delta =
            when (event.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> 0
            }
        if (delta != 0 && event.type == KeyEventType.KeyDown) move(delta)
        delta != 0
    }

/** 키보드로 옮긴 초점이 안쪽에 있는 동안 두르는 테두리. 초점이 바뀌면 다시 그리기만 하고 재구성은 없음. */
@Composable
internal fun Modifier.focusRing(color: Color): Modifier {
    val focused = remember { mutableStateOf(false) }
    val keyboard = LocalKeyboardUsed.current
    return onFocusChanged { focused.value = it.hasFocus }.drawWithContent {
        drawContent()
        if (focused.value && keyboard.value) {
            val line = 2.dp.toPx()
            drawRoundRect(
                color,
                Offset(line / 2, line / 2),
                Size(size.width - line, size.height - line),
                CornerRadius(4.dp.toPx()),
                Stroke(line),
            )
        }
    }
}

/** 마지막 조작이 키보드였는지 여부. 마우스로 누른 컴포넌트에는 초점 테두리를 그리지 않기 위한 값. */
internal val LocalKeyboardUsed = staticCompositionLocalOf { mutableStateOf(true) }

/** 안쪽의 키 입력과 마우스 누름으로 [used]를 갱신. */
internal fun Modifier.trackKeyboard(used: MutableState<Boolean>): Modifier =
    onPreviewKeyEvent {
        if (it.type == KeyEventType.KeyDown) used.value = true
        false
    }.pointerInput(used) {
        awaitPointerEventScope {
            while (true) {
                if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) used.value = false
            }
        }
    }
