package dawn.desktop.statusbar

import androidx.compose.ui.ImageComposeScene
import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitWindow
import dawn.desktop.ui.SCENE_HEIGHT
import dawn.desktop.ui.SCENE_WIDTH
import dawn.desktop.ui.SceneRaster
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

private const val SCALE = 3
private const val GAP = 4

class PopupSceneTest {
    /** Compose의 그림 구현은 처음 여는 Compose 장면이 등록. 앱에서는 `application`이 같은 일을 함. */
    private val raster = ImageComposeScene(1, 1) {}.close().let { SceneRaster() }

    private fun render(
        picture: StatusBarPicture,
        frame: Int,
        hour: Int,
    ): ByteArray {
        raster.render { drawPopupScene(picture, frame, hour) }
        return raster.rgba()
    }

    @Test
    fun `모든 활동은 빈 곳 없이 그려지고 시간에 따라 달라진다`() {
        val rests = LimitWindow.entries
        Activity.entries.forEach { activity ->
            listOf(10, 18, 23).forEach { hour ->
                rests.forEach { rest ->
                    val picture = scenePicture(activity, rest = rest)
                    val frames = (0..40).map { render(picture, it, hour) }
                    val opaque = frames.first().filterIndexed { i, _ -> i % 4 == 3 }.all { it == (-1).toByte() }
                    assertTrue(opaque, "$activity")
                    assertTrue(frames.map { it.contentHashCode() }.toSet().size > 1, "$activity $hour $rest")
                }
            }
        }
    }

    @Test
    fun `여섯 지역의 모든 적 그림이 있다`() =
        (0 until 6).forEach { region ->
            listOf(Activity.Hunting, Activity.Onslaught, Activity.BossFight).forEach { activity ->
                (0..200 step 2).forEach { render(scenePicture(activity, stage = region * 20 + 1), it, 10) }
            }
        }

    @Test
    fun `한눈에 보는 장면 모음 그림`() {
        val down = ActorLook(0f, HealthLevel.Down, halo = false)
        val low = ActorLook(0.1f, HealthLevel.Critical, halo = true)
        val rows =
            listOf(
                Row(scenePicture(Activity.Patrol), 10, listOf(0, 3, 6, 9)),
                Row(scenePicture(Activity.Hunting, stage = 21), 10, listOf(5, 9, 13, 22)),
                Row(scenePicture(Activity.Onslaught, stage = 41), 10, listOf(5, 7, 13, 19)),
                Row(scenePicture(Activity.BossFight, stage = 61), 10, listOf(0, 2, 6, 7)),
                Row(scenePicture(Activity.Upkeep), 10, listOf(0, 3, 6, 9)),
                Row(scenePicture(Activity.Resting), 10, listOf(0, 30, 50, 70)),
                Row(scenePicture(Activity.Resting), 18, listOf(10, 40, 60, 90)),
                Row(scenePicture(Activity.Resting), 23, listOf(0, 6, 12, 18)),
                Row(scenePicture(Activity.Retired), 10, listOf(0, 4, 8, 12)),
                Row(scenePicture(Activity.Retired, rest = LimitWindow.Weekly), 10, listOf(0, 4, 8, 12)),
                Row(scenePicture(Activity.Growth), 10, listOf(0, 2, 4, 6)),
                Row(scenePicture(Activity.Patrol, down, stage = 81), 10, listOf(0, 3, 6, 9)),
                Row(scenePicture(Activity.Hunting, low, stage = 101), 10, listOf(9, 13, 17, 21)),
            )
        val width = SCENE_WIDTH * SCALE + GAP
        val height = SCENE_HEIGHT * SCALE + GAP
        val sheet = BufferedImage(width * 4, height * rows.size, BufferedImage.TYPE_INT_RGB)
        val canvas = sheet.createGraphics()
        rows.forEachIndexed { y, row ->
            row.frames.forEachIndexed { x, frame ->
                val bytes = render(row.picture, frame, row.hour)
                val image = BufferedImage(SCENE_WIDTH, SCENE_HEIGHT, BufferedImage.TYPE_INT_RGB)
                repeat(SCENE_WIDTH * SCENE_HEIGHT) { i ->
                    val (r, g, b) = (0..2).map { bytes[i * 4 + it].toInt() and 0xFF }
                    image.setRGB(i % SCENE_WIDTH, i / SCENE_WIDTH, r shl 16 or (g shl 8) or b)
                }
                canvas.drawImage(image, x * width, y * height, SCENE_WIDTH * SCALE, SCENE_HEIGHT * SCALE, null)
            }
        }
        canvas.dispose()
        val file = File("build/popup/scene-sheet.png")
        file.parentFile.mkdirs()
        ImageIO.write(sheet, "png", file)
    }

    private class Row(
        val picture: StatusBarPicture,
        val hour: Int,
        val frames: List<Int>,
    )
}
