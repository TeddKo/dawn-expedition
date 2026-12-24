package dawn.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dawn.core.SPRITE_SIZE

/** 누름을 받을지 정하는 밀리초 시계. 테스트에서 바꿈. */
val LocalClickClock = staticCompositionLocalOf<() -> Long> { { System.nanoTime() / NANOS_PER_MILLI } }

private const val NANOS_PER_MILLI = 1_000_000

/** 두 번 누름의 둘째를 버리는 시간. */
const val SETTLE_MILLIS = 400L

private val CELL_PICTURE = 48.dp
private val PORTRAIT_PICTURE = 96.dp
private val cellShape = RoundedCornerShape(8.dp)

/** [key]가 나타나거나 바뀐 뒤 [SETTLE_MILLIS]가 지났는지. */
@Composable
fun rememberSettled(key: Any?): () -> Boolean {
    val clock = LocalClickClock.current
    return remember(key, clock) {
        val since = clock();
        { clock() - since >= SETTLE_MILLIS }
    }
}

/**
 * 이름과 설명 오른쪽에 단추 하나를 둔 줄. 단추를 누를 수 없는 까닭은 [detail]에 적음.
 *
 * 두 번 누름이 다른 일을 하지 않도록, 방금 나타났거나 [button]이 바뀐 단추는 잠깐 누름을 받지 않음.
 */
@Composable
fun AppAction(
    title: String,
    detail: String,
    button: String,
    enabled: Boolean,
    picture: ImageBitmap? = null,
    onClick: () -> Unit,
) {
    val settled = rememberSettled(button)
    val press = { if (settled()) onClick() }
    when (LocalUiStyle.current) {
        UiStyle.Mac -> {
            val pictures = remember(picture) { listOfNotNull(picture?.let(::pngOf)) }
            val data =
                NodeData(NodeKind.Note, title, text = button, detail = detail, enabled = enabled, pictures = pictures)
            NativeNode(data, { press() })
        }

        UiStyle.Windows -> {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (picture != null) WindowsPicture(picture)
                Column(Modifier.weight(1f)) {
                    if (title != button) WindowsText(title, WindowsType.body)
                    if (detail.isNotEmpty()) WindowsWrapped(detail)
                }
                val name = if (title == button) button else "$title, $button"
                val spoken = Modifier.semantics { contentDescription = name }
                WindowsButton(press, spoken, enabled) { WindowsText(button, WindowsType.caption) }
            }
        }
    }
}

/** 그림 칸. [known]이 아니면 그림을 윤곽으로만 보이고 [spoken]을 대신 읽어 줌. */
@Composable
fun AppCell(
    label: String,
    picture: ImageBitmap,
    known: Boolean,
    spoken: String = "",
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) = Figure(label, picture, known, spoken, "Cell", CELL_PICTURE, modifier, onClick)

/** 마지막 줄에서 칸의 너비를 맞추는 빈 자리. */
@Composable
fun AppCellSpace(modifier: Modifier = Modifier) =
    when (LocalUiStyle.current) {
        UiStyle.Mac -> NativeNode(NodeData(NodeKind.Choice, tone = "Space"))
        UiStyle.Windows -> Spacer(modifier)
    }

/** 자세한 화면의 큰 그림과 이름. */
@Composable
fun AppPortrait(
    label: String,
    picture: ImageBitmap,
    known: Boolean = true,
    modifier: Modifier = Modifier,
) = Figure(label, picture, known, "", "Portrait", PORTRAIT_PICTURE, modifier, null)

@Composable
private fun Figure(
    label: String,
    picture: ImageBitmap,
    known: Boolean,
    spoken: String,
    tone: String,
    size: Dp,
    modifier: Modifier,
    onClick: (() -> Unit)?,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        val png = remember(picture) { firstFramePng(picture) }
        val kind = if (known) tone else "${tone}Shadow"
        NativeNode(NodeData(NodeKind.Choice, label, text = png, help = spoken, tone = kind), { onClick?.invoke() })
    }

    UiStyle.Windows -> {
        val colors = LocalWindowsColors.current
        val press =
            if (onClick == null) {
                Modifier
            } else {
                Modifier
                    .focusRing(colors.text)
                    .background(colors.card, cellShape)
                    .border(1.dp, colors.outline.copy(alpha = 0.4f), cellShape)
                    .clickable(role = Role.Button, onClick = onClick)
            }
        Column(
            modifier
                .then(press)
                .semantics(mergeDescendants = true) {
                    if (spoken.isNotEmpty()) contentDescription = spoken
                }.padding(horizontal = 1.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(Modifier.size(size)) {
                drawImage(
                    picture,
                    srcSize = IntSize(SPRITE_SIZE, SPRITE_SIZE),
                    dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
                    filterQuality = FilterQuality.None,
                    colorFilter = if (known) null else ColorFilter.tint(colors.outline),
                )
            }
            BasicText(
                label,
                style = WindowsType.caption.copy(color = colors.text, textAlign = TextAlign.Center),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 넘겨 보는 내용 뒤에 붙는 긴 목록. 보이는 줄만 그림. */
class AppRows(
    val count: Int,
    val key: (Int) -> Any,
    /** macOS에서 한 번에 더 만드는 줄의 수. */
    val page: Int = 24,
    val row: @Composable (Int) -> Unit,
)
