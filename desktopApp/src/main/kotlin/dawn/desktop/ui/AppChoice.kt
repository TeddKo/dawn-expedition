package dawn.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dawn.core.SPRITE_SIZE
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import java.util.Base64

private val PICTURE_SIZE = 48.dp
private val choiceShape = RoundedCornerShape(8.dp)

/**
 * 하나를 고르는 큰 줄. [picture]는 동작 그림이고 첫 칸만 보임. 고른 줄은 테두리와 표시로 알림.
 */
@Composable
fun AppChoice(
    label: String,
    detail: String = "",
    picture: ImageBitmap? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        val png = remember(picture) { picture?.let(::firstFramePng).orEmpty() }
        NativeNode(NodeData(NodeKind.Choice, label, text = png, detail = detail, on = selected), { onClick() })
    }

    UiStyle.Windows -> {
        val colors = LocalWindowsColors.current
        Row(
            Modifier
                .fillMaxWidth()
                .focusRing(windowsTextColor())
                .background(colors.card, choiceShape)
                .border(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.outline, choiceShape)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (picture != null) {
                Canvas(Modifier.size(PICTURE_SIZE)) {
                    drawImage(
                        picture,
                        srcSize = IntSize(SPRITE_SIZE, SPRITE_SIZE),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        filterQuality = FilterQuality.None,
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                WindowsText(label, WindowsType.body)
                if (detail.isNotEmpty()) WindowsWrapped(detail)
            }
            if (selected) WindowsText("✓", WindowsType.title)
        }
    }
}

/** SwiftUI에 넘기는, 동작 그림 첫 칸의 base64 PNG. */
internal fun firstFramePng(strip: ImageBitmap): String {
    val whole = Image.makeFromBitmap(strip.asSkiaBitmap())
    val surface =
        org.jetbrains.skia.Surface
            .makeRasterN32Premul(SPRITE_SIZE, SPRITE_SIZE)
    val frame = IRect.makeWH(SPRITE_SIZE, SPRITE_SIZE).toRect()
    surface.canvas.drawImageRect(whole, frame, frame)
    val data = checkNotNull(surface.makeImageSnapshot().encodeToData()) { "그림을 PNG로 만들지 못함" }
    return Base64.getEncoder().encodeToString(data.bytes)
}
