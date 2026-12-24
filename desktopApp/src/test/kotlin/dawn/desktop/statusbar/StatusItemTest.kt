package dawn.desktop.statusbar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.IntSize
import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.desktop.decode
import dawn.desktop.renderPng
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.TrayHost
import dawn.desktop.ui.rgbaBytes
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class StatusItemTest {
    private class FakeTray : TrayHost {
        override val dark = false
        val images = mutableListOf<ImageBitmap>()
        val tooltips = mutableListOf<String>()

        override fun show(image: ImageBitmap) {
            images += image
        }

        override fun tooltip(text: String) {
            tooltips += text
        }

        override fun relabel(
            names: List<String>,
            font: String,
        ) = Unit

        override fun close() = Unit
    }

    private val look = ActorLook(0.5f, HealthLevel.Healthy, halo = false)
    private val picture = StatusBarPicture(Activity.Hunting, 0, 42, dark = false, hero = look, pet = look)

    @Test
    fun `화면이 잠들면 그림 시계가 깨어나지 않고 다시 보이면 이어서 움직인다`() =
        runBlocking {
            val frame = mutableIntStateOf(5)
            var waits = 0
            animate(still = false, visible = false, 125, frame) { waits++ }
            assertEquals(0, waits)
            assertEquals(5, frame.intValue)

            val waited = mutableListOf<Long>()
            assertFailsWith<CancellationException> {
                animate(still = false, visible = true, 125, frame) {
                    waited += it
                    if (waited.size == 3) throw CancellationException()
                }
            }
            assertEquals(listOf(125L, 125L, 125L), waited)
            assertEquals(7, frame.intValue)

            animate(still = true, visible = true, 125, frame) { waits++ }
            assertEquals(ICON_STILL_FRAME, frame.intValue)
            assertEquals(0, waits)
        }

    @Test
    fun `그린 그림은 화면 함수가 그린 그림과 같다`() {
        listOf(true, false).forEach { wide ->
            val size = if (wide) WideIconSize else SquareIconSize
            val expected =
                decode(renderPng(size) { if (wide) WideStatusBarIcon(picture) else SquareStatusBarIcon(picture) })

            val actual = renderIcon(picture, wide).toPixelMap()

            assertEquals(size, IntSize(actual.width, actual.height))
            val different =
                (0 until size.height).sumOf { y ->
                    (0 until size.width).count { x -> actual[x, y].toArgb() != expected.getRGB(x, y) }
                }
            assertEquals(0, different, "wide=$wide")
        }
    }

    @Test
    fun `픽셀은 RGBA 순서의 바이트로 넘긴다`() {
        val image = ImageBitmap(1, 1)
        Canvas(image).drawRect(0f, 0f, 1f, 1f, Paint().apply { color = Color(0xFF102030) })

        assertEquals(listOf<Byte>(0x10, 0x20, 0x30, -1), rgbaBytes(image).toList())
    }

    @Test
    fun `그림이나 설명이 바뀔 때만 상태바에 보낸다`() {
        val tray = FakeTray()
        var shown by mutableStateOf(picture)
        var tooltip by mutableStateOf("첫째")
        var frame by mutableStateOf(0)
        var composed = 0
        val scene =
            ControlScene(IntSize(1, 1)) {
                composed++
                StatusItem(tray, shown, wide = true, tooltip) { frame }
            }
        scene.settle()

        shown = picture.copy()
        scene.settle()
        frame = 1
        repeat(3) { scene.settle() }
        assertEquals(1, composed, "프레임이 바뀌어도 화면 함수를 다시 실행하지 않음")
        tooltip = "둘째"
        repeat(3) { scene.settle() }

        assertEquals(2, tray.images.size)
        assertEquals(listOf("첫째", "둘째"), tray.tooltips)
    }
}
