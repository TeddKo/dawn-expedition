package dawn.desktop.statusbar

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import dawn.core.SPRITE_SIZE
import dawn.desktop.quest.BannerArt
import dawn.desktop.quest.IconArt
import dawn.desktop.ui.SCENE_HEIGHT
import dawn.desktop.ui.SCENE_WIDTH
import java.util.Collections

/** 남겨 두는 배너의 수. 한 장이 47KB. */
internal const val BANNER_CACHE = 8

/** 남겨 두는 작은 그림의 수. 한 장이 4KB. */
private const val ICON_CACHE = 64

private const val GUARDIAN_SCALE = 2
private const val FEET_LINE = 62
private const val DIM_ICON = 0.35f
private const val DIM_BANNER = 0.55f

private fun <K, V> recent(size: Int): MutableMap<K, V> =
    Collections.synchronizedMap(
        object : LinkedHashMap<K, V>(size, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>) = this.size > size
        },
    )

private val icons = recent<IconArt, ImageBitmap>(ICON_CACHE)
private val banners = recent<BannerArt, ImageBitmap>(BANNER_CACHE)

internal val cachedBanners get() = banners.size

private fun picture(
    width: Int,
    height: Int,
    draw: DrawScope.() -> Unit,
): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    val size = Size(width.toFloat(), height.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), size, draw)
    return bitmap
}

private fun DrawScope.frame(
    strip: ImageBitmap,
    left: Int,
    top: Int,
    scale: Int,
    alpha: Float = 1f,
) = drawImage(
    strip,
    srcSize = IntSize(SPRITE_SIZE, SPRITE_SIZE),
    dstOffset = IntOffset(left, top),
    dstSize = IntSize(SPRITE_SIZE * scale, SPRITE_SIZE * scale),
    alpha = alpha,
    filterQuality = FilterQuality.None,
)

/** [art]의 32x32 그림. 동작 그림은 첫 장. */
internal fun iconOf(art: IconArt): ImageBitmap =
    icons.getOrPut(art) {
        val item = art.source.removePrefix("item:")
        val strip = if (item == art.source) spriteOf(item) else loadSprite("/items/$item.png")
        picture(SPRITE_SIZE, SPRITE_SIZE) { frame(strip, 0, 0, 1, if (art.dim) DIM_ICON else 1f) }
    }

/** 배경 앞에 수호자를 두 배로 세운 멈춘 그림. */
internal fun bannerOf(art: BannerArt): ImageBitmap =
    banners.getOrPut(art) {
        picture(SCENE_WIDTH, SCENE_HEIGHT) {
            drawImage(loadSprite("/scenes/${art.scene}.png"), colorFilter = art.biome?.let { tints[it] })
            art.guardians.forEachIndexed { i, sprite ->
                val middle = SCENE_WIDTH * (i + 1) / (art.guardians.size + 1)
                val top = FEET_LINE - (opaqueRows(sprite).last + 1) * GUARDIAN_SCALE
                frame(spriteOf(sprite), middle - SPRITE_SIZE * GUARDIAN_SCALE / 2, top, GUARDIAN_SCALE)
            }
            if (art.dim) drawRect(Color.Black, alpha = DIM_BANNER)
        }
    }
