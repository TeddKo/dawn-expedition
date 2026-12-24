package dawn.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Image
import java.util.Base64

private val bannerShape = RoundedCornerShape(12.dp)

/** SwiftUI에 보내는 그림 전체의 PNG. */
internal fun pngOf(picture: ImageBitmap): String {
    val data = checkNotNull(Image.makeFromBitmap(picture.asSkiaBitmap()).encodeToData()) { "그림을 PNG로 만들지 못함" }
    return Base64.getEncoder().encodeToString(data.bytes)
}

/** 멈춘 배너. [label]은 그림을 읽어 주는 글. */
@Composable
fun AppBanner(
    label: String,
    picture: ImageBitmap,
) = when (LocalUiStyle.current) {
    UiStyle.Mac -> {
        val png = remember(picture) { pngOf(picture) }
        NativeNode(NodeData(NodeKind.Banner, label, pictures = listOf(png)))
    }

    UiStyle.Windows -> {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val shown = Modifier.size((SCENE_WIDTH * 2).dp, (SCENE_HEIGHT * 2).dp).clip(bannerShape)
            Pixels(
                picture,
                shown.semantics {
                    contentDescription = label
                    role = Role.Image
                },
            )
        }
    }
}

/** 픽셀이 번지지 않게 늘린 그림. */
@Composable
private fun Pixels(
    picture: ImageBitmap,
    modifier: Modifier,
) = Canvas(modifier) {
    drawImage(picture, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
}

/** 줄 앞의 작은 그림. 이름은 줄의 글이 읽어 주므로 설명이 없음. */
@Composable
internal fun WindowsPicture(
    picture: ImageBitmap,
    size: Dp = 32.dp,
) = Pixels(picture, Modifier.size(size))
