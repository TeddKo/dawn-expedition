package dawn.desktop.statusbar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dawn.desktop.ui.TrayHost
import kotlinx.coroutines.delay

/** 창 없이 상태바 그림을 그리는 그림판. 비트맵과 픽셀 배열을 다시 써서 프레임마다 새로 만들지 않음. */
internal class IconRaster(
    private val wide: Boolean,
) {
    private val size = if (wide) WideIconSize else SquareIconSize
    val image = ImageBitmap(size.width, size.height)
    private val canvas = Canvas(image)
    private val scope = CanvasDrawScope()
    private val area = Size(size.width.toFloat(), size.height.toFloat())
    private var look: Any? = null
    private var shown = IntArray(size.width * size.height)
    private var drawn = IntArray(size.width * size.height)

    /** [picture]를 그리고 지난번과 픽셀이 달라졌는지 여부. */
    fun render(picture: StatusBarPicture): Boolean {
        // 모습이 같으면 픽셀도 같아 다시 그리지 않음.
        val shot = iconShotOf(picture, if (wide) wideStage else squareStage)
        val next = lookOf(picture, wide, shot)
        if (next == look) return false
        look = next
        scope.draw(Density(1f), LayoutDirection.Ltr, canvas, area) {
            drawRect(Color.Transparent, blendMode = BlendMode.Clear)
            if (wide) drawWideIcon(picture, shot) else drawSquareIcon(picture, shot)
        }
        image.readPixels(drawn)
        if (drawn.contentEquals(shown)) return false
        shown = drawn.also { drawn = shown }
        return true
    }
}

/** 상태바 그림이 프레임에 따라 달라지는 모든 것. */
private fun lookOf(
    picture: StatusBarPicture,
    wide: Boolean,
    shot: IconShot,
): Any {
    val standing = if (wide) slotted(picture) else picture
    return standing.copy(frame = 0) to shot
}

/** 창 없이 그린 상태바 그림. [wide]는 가로로 긴 [WideIconSize] 그림. */
internal fun renderIcon(
    picture: StatusBarPicture,
    wide: Boolean,
): ImageBitmap = IconRaster(wide).apply { render(picture) }.image

/**
 * [visible]한 동안 [frameMillis]마다 [frame]을 다음 그림으로 바꿈.
 *
 * 볼 수 없거나 [still]이면 곧바로 끝나 깨어나지 않음.
 */
internal suspend fun animate(
    still: Boolean,
    visible: Boolean,
    frameMillis: Long,
    frame: MutableIntState,
    pause: suspend (Long) -> Unit = { delay(it) },
) {
    if (still) frame.intValue = ICON_STILL_FRAME
    while (!still && visible) {
        pause(frameMillis)
        frame.intValue = (frame.intValue + 1) % FRAME_CYCLE
    }
}

/** [tray]의 그림과 설명. 픽셀이 바뀔 때만 다시 보냄. [frame]은 화면 함수 밖에서만 읽음. */
@Composable
internal fun StatusItem(
    tray: TrayHost,
    picture: StatusBarPicture,
    wide: Boolean,
    tooltip: String,
    frame: () -> Int,
) {
    val raster = remember(tray, wide) { IconRaster(wide) }
    LaunchedEffect(raster, picture) {
        snapshotFlow(frame).collect { if (raster.render(picture.copy(frame = it))) tray.show(raster.image) }
    }
    LaunchedEffect(tray, tooltip) { tray.tooltip(tooltip) }
}
