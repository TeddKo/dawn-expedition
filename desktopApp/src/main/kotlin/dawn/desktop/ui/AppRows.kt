package dawn.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap

/** 누를 수 있는 값 둘을 가진 한도 줄의 조작. */
class RowClicks(
    val amount: () -> Unit,
    val time: () -> Unit,
)

/** 이름, 막대, 비율, 리셋까지의 시간을 열을 맞춰 한 줄에 보이는 한도. */
data class LimitLine(
    val name: String,
    val ratio: Float,
    val tone: MeterTone,
    val amount: String,
    val time: String,
    val help: String,
    val mark: Float? = null,
    val spoken: String = name,
)

/** [clicks]가 null이면 누를 것이 없는 줄. */
@Composable
fun AppLimitRow(
    line: LimitLine,
    clicks: RowClicks? = null,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(
            NodeData(
                NodeKind.LimitRow,
                line.name,
                text = line.amount,
                time = line.time,
                help = line.help,
                value = line.ratio.toDouble().coerceIn(0.0, 1.0),
                mark = line.mark?.toDouble() ?: -1.0,
                tone = line.tone.name,
                on = clicks != null,
            ),
            { if (it == "time") clicks?.time?.invoke() else clicks?.amount?.invoke() },
        )
    }

    UiStyle.Windows -> {
        WindowsLimitRow(line, clicks)
    }
}

/** 고리 게이지와 도구 표시, 제목과 계정 이름, 오른쪽의 값과 시간. [dim]이면 흐린 한 줄. */
@Composable
fun AppRingRow(
    line: LimitLine,
    subtitle: String,
    monogram: String,
    dim: Boolean,
    clicks: RowClicks,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(
            NodeData(
                NodeKind.RingRow,
                line.name,
                text = line.amount,
                detail = subtitle,
                time = line.time,
                help = line.help,
                monogram = monogram,
                value = line.ratio.toDouble().coerceIn(0.0, 1.0),
                mark = line.mark?.toDouble() ?: -1.0,
                tone = line.tone.name,
                on = dim,
            ),
            { if (it == "time") clicks.time() else clicks.amount() },
        )
    }

    UiStyle.Windows -> {
        WindowsRingRow(line, subtitle, monogram, dim, clicks)
    }
}

/** 둥근 묶음의 모양. [List]는 줄 사이에 가는 선, [Plain]은 바탕 없는 구역. */
enum class GroupStyle { Card, List, Plain }

/** [title]과 도구 표시 [monogram]을 위에 둔 묶음. */
@Composable
fun AppGroup(
    title: String = "",
    monogram: String = "",
    style: GroupStyle = GroupStyle.Card,
    content: @Composable () -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(NodeData(NodeKind.Group, title, monogram = monogram, tone = style.name), content = content)
    }

    UiStyle.Windows -> {
        WindowsGroup(title, monogram, style, content)
    }
}

/** 두 줄까지 쓰는 흐린 글. 넘치면 말줄임하고, 올려 두거나 읽어 줄 때는 전체 글. */
@Composable
fun AppStatusLine(text: String) =
    when (LocalUiStyle.current) {
        UiStyle.Mac -> NativeNode(NodeData(NodeKind.Line, text))
        UiStyle.Windows -> WindowsStatusLine(text)
    }

/** 왼쪽에 이름, 오른쪽에 값을 둔 한 줄. */
@Composable
fun AppValueRow(
    name: String,
    value: String,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> NativeNode(NodeData(NodeKind.ValueRow, name, text = value))
    UiStyle.Windows -> WindowsValueRow(name, value)
}

/** 흐린 설명 한 줄과 그 오른쪽의 작은 단추. [monogram]이 있으면 앞에 도구 표시. */
@Composable
fun AppNote(
    text: String,
    monogram: String = "",
    button: String = "",
    onClick: () -> Unit = {},
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> NativeNode(NodeData(NodeKind.Note, text, text = button, monogram = monogram), { onClick() })
    UiStyle.Windows -> WindowsNote(text, monogram, button, onClick)
}

/** 누르면 자세한 화면으로 가는 목록 한 줄. */
@Composable
fun AppNavRow(
    monogram: String,
    title: String,
    caption: String,
    picture: ImageBitmap? = null,
    onClick: () -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        val pictures = remember(picture) { listOfNotNull(picture?.let(::pngOf)) }
        val data = NodeData(NodeKind.NavRow, title, detail = caption, monogram = monogram, pictures = pictures)
        NativeNode(data, { onClick() })
    }

    UiStyle.Windows -> {
        WindowsNavRow(monogram, title, caption, picture, onClick)
    }
}

/** 그림과 이름으로 된 탭. */
@Composable
fun AppTabs(
    label: String,
    options: List<String>,
    icons: List<AppIcon>,
    selected: Int,
    onSelect: (Int) -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(
            NodeData(NodeKind.Tabs, label, text = icons.joinToString(","), options = options, selected = selected),
            { onSelect(it.toInt()) },
        )
    }

    UiStyle.Windows -> {
        WindowsTabs(label, options, icons, selected, onSelect)
    }
}

/** 누르면 [items]의 목록을 여는 아이콘 단추. */
@Composable
fun AppMenuButton(
    icon: AppIcon,
    label: String,
    items: List<String>,
    onSelect: (Int) -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        NativeNode(
            NodeData(NodeKind.MenuButton, label, text = icon.name, options = items),
            { onSelect(it.toInt()) },
        )
    }

    UiStyle.Windows -> {
        WindowsMenuButton(icon, label, items, onSelect)
    }
}
