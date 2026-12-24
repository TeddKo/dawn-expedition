package dawn.desktop

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.IntSize
import org.jetbrains.skia.EncodedImageFormat
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

private const val CHANNEL_TOLERANCE = 2
private const val MAX_DIFF_RATIO = 0.001

fun renderPng(
    size: IntSize,
    content: @Composable () -> Unit,
): ByteArray {
    val scene = ImageComposeScene(size.width, size.height, content = content)
    try {
        return checkNotNull(scene.render().encodeToData(EncodedImageFormat.PNG)).bytes
    } finally {
        scene.close()
    }
}

fun decode(png: ByteArray): BufferedImage = ImageIO.read(png.inputStream())

/** 기준 그림과의 비교. `-PrecordGoldens`로 실행하면 비교 대신 기록. */
fun assertGolden(
    id: String,
    png: ByteArray,
) {
    val golden = File("src/test/goldens/$id.png")
    if (System.getProperty("recordGoldens") == "true") {
        golden.parentFile.mkdirs()
        golden.writeBytes(png)
        return
    }
    check(golden.isFile) { "기준 그림 없음: $golden (-PrecordGoldens로 기록)" }
    val expected = ImageIO.read(golden)
    val actual = decode(png)
    val sameSize = expected.width == actual.width && expected.height == actual.height
    val different = if (sameSize) differentPixels(expected, actual) else Int.MAX_VALUE
    if (different > expected.width * expected.height * MAX_DIFF_RATIO) {
        val report = File("build/golden-failures/$id.png")
        report.parentFile.mkdirs()
        report.writeBytes(png)
        throw AssertionError("기준 그림과 다름: $id, 다른 픽셀 $different, 실제 그림 $report")
    }
}

private fun differentPixels(
    a: BufferedImage,
    b: BufferedImage,
): Int =
    (0 until a.height).sumOf { y ->
        (0 until a.width).count { x ->
            val p = a.getRGB(x, y)
            val q = b.getRGB(x, y)
            listOf(0, 8, 16, 24).any { abs((p ushr it and 0xFF) - (q ushr it and 0xFF)) > CHANNEL_TOLERANCE }
        }
    }
