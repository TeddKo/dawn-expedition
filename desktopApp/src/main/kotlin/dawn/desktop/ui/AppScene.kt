package dawn.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import androidx.compose.ui.graphics.Canvas as BitmapCanvas

/** 장면의 논리 크기. 화면에는 두 배로 표시. */
const val SCENE_WIDTH = 164
const val SCENE_HEIGHT = 72

/** 움직임을 멈췄을 때 보이는 프레임. 사냥 장면에서 치는 순간. */
const val SCENE_STILL_FRAME = 10

private const val SCENE_FRAME_MILLIS = 125L
private const val SHOWN_SCALE = 2
private const val CORNER = 12

/** SwiftUI 팝업에 장면의 RGBA 픽셀을 보내는 곳. */
internal val LocalSceneSink =
    staticCompositionLocalOf<(ByteArray) -> Unit> {
        { if (MacPopup.available) MacPopup.scene(SCENE_WIDTH, SCENE_HEIGHT, it) }
    }

/** 장면 한 장을 논리 크기 그대로 그리는 그림판. 프레임마다 같은 비트맵을 다시 사용. */
internal class SceneRaster {
    val bitmap = ImageBitmap(SCENE_WIDTH, SCENE_HEIGHT)
    private val canvas = BitmapCanvas(bitmap)
    private val scope = CanvasDrawScope()
    private val size = Size(SCENE_WIDTH.toFloat(), SCENE_HEIGHT.toFloat())

    fun render(draw: DrawScope.() -> Unit) = scope.draw(Density(1f), LayoutDirection.Ltr, canvas, size, draw)

    fun rgba(): ByteArray {
        val info = ImageInfo(SCENE_WIDTH, SCENE_HEIGHT, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
        return checkNotNull(bitmap.asSkiaBitmap().readPixels(info))
    }
}

/**
 * [draw]가 그리는 움직이는 장면. [moving]이 아니면 멈춘 한 장.
 *
 * 프레임 번호는 그리는 단계와 보내는 곳에서만 읽어 화면 함수를 다시 실행하지 않음.
 * [look]은 프레임의 모습으로, 지난번과 같으면 다시 그리지 않음.
 */
@Composable
fun AppScene(
    label: String,
    moving: Boolean,
    look: (frame: Int) -> Any = { it },
    draw: DrawScope.(frame: Int) -> Unit,
) {
    val raster = remember { SceneRaster() }
    val frame = remember { mutableIntStateOf(0) }
    val clock = remember { intArrayOf(0) }
    val mac = LocalUiStyle.current == UiStyle.Mac
    val sink = LocalSceneSink.current

    fun paint() = raster.render { draw(if (moving) frame.intValue else SCENE_STILL_FRAME) }
    LaunchedEffect(moving, mac, draw, sink) {
        if (mac) {
            paint()
            sink(raster.rgba())
        }
        while (moving) {
            delay(SCENE_FRAME_MILLIS)
            val next = ++clock[0]
            if (look(next) == look(frame.intValue)) continue
            frame.intValue = next
            if (mac) {
                paint()
                sink(raster.rgba())
            }
        }
    }
    if (mac) {
        NativeNode(NodeData(NodeKind.Scene, label))
    } else {
        val shown = Modifier.size((SCENE_WIDTH * SHOWN_SCALE).dp, (SCENE_HEIGHT * SHOWN_SCALE).dp)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Hint(label) {
                Canvas(shown.clip(RoundedCornerShape(CORNER.dp)).semantics { contentDescription = label }) {
                    paint()
                    drawImage(
                        raster.bitmap,
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        filterQuality = FilterQuality.None,
                    )
                }
            }
        }
    }
}
