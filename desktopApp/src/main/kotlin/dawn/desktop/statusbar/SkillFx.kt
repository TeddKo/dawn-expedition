package dawn.desktop.statusbar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.serialization.Serializable

/** 효과의 모양. 자료 파일에는 소문자로 적음. */
@Serializable
internal enum class FxShape {
    Slash,
    Thrust,
    Shot,
    Rain,
    Bolt,
    Burst,
    Beam,
    Wave,
    Quake,
    Vortex,
    Shield,
    Heal,
    Aura,
    Bind,
    Summon,
    Breath,
    Mark,
    Swarm,
}

/** 효과의 색 계열. */
@Serializable
internal enum class FxTone { Forest, Crystal, Thunder, Wind, Flame, Light, Dark, Ice, Water, Blood, Steel, Gold }

/** 맞은 자리에 흩어지는 조각의 종류. */
@Serializable
internal enum class FxDetail {
    None,
    Sparks,
    Leaves,
    Shards,
    Feathers,
    Embers,
    Bubbles,
    Runes,
    Stars,
    Bones,
    Coins,
    Pages,
    Snow,
    Smoke,
    Notes,
}

/** 기술 하나의 효과. `size`는 1(기본 공격)에서 4(보스 필살기). */
@Serializable
internal data class SkillFx(
    val shape: FxShape,
    val tone: FxTone,
    val size: Int = 1,
    val count: Int = 1,
    val detail: FxDetail = FxDetail.None,
    val shake: Boolean = false,
    val flash: Boolean = false,
)

/** 색 계열의 밝은 심지, 몸통, 어두운 테두리. */
internal class FxColors(
    val core: Color,
    val body: Color,
    val edge: Color,
)

private fun colors(
    core: Long,
    body: Long,
    edge: Long,
) = FxColors(Color(core), Color(body), Color(edge))

internal fun fxColorsOf(tone: FxTone): FxColors = toneColors[tone.ordinal]

private val toneColors =
    listOf(
        colors(0xFFEFFFD6, 0xFF5CCB45, 0xFF17421C),
        colors(0xFFFBE9FF, 0xFFC46CF0, 0xFF3C1660),
        colors(0xFFFFFFE0, 0xFFFFD420, 0xFF6A4300),
        colors(0xFFF0FFFC, 0xFF52DDBE, 0xFF0D4A4E),
        colors(0xFFFFF3B8, 0xFFFF6A1F, 0xFF6E120A),
        colors(0xFFFFFFFF, 0xFFFFE680, 0xFF7A5A12),
        colors(0xFFF0C8FF, 0xFF8038C8, 0xFF12071F),
        colors(0xFFFFFFFF, 0xFF7CCBFF, 0xFF15407A),
        colors(0xFFD8F4FF, 0xFF2E86F0, 0xFF0C2468),
        colors(0xFFFFC8C0, 0xFFE02234, 0xFF4A0410),
        colors(0xFFFFFFFF, 0xFFB4C0D4, 0xFF242A3C),
        colors(0xFFFFFBD0, 0xFFF4A81C, 0xFF5E3402),
    )

/** 화면 번쩍임. 캐릭터를 덮지 않게 배경 바로 위에 그림. */
internal fun DrawScope.drawFxFlash(
    shot: FxShot,
    tone: FxTone,
) {
    if (shot.flash) drawRect(fxColorsOf(tone).core, alpha = FLASH_ALPHA)
}

/** 효과 한 프레임. 모든 테두리, 몸통, 심지 순서로 그려 어느 배경에서도 읽힘. */
internal fun DrawScope.drawFx(
    shot: FxShot,
    tone: FxTone,
) {
    val colors = fxColorsOf(tone)

    fun dot(
        pixel: FxPixel,
        color: Color,
        grow: Int = 0,
    ) = drawRect(
        color,
        Offset((pixel.x - grow).toFloat(), (pixel.y - grow).toFloat()),
        Size((pixel.width + grow * 2).toFloat(), (pixel.height + grow * 2).toFloat()),
    )
    shot.pixels.forEach { dot(it, colors.edge, grow = 1) }
    shot.pixels.forEach { if (!it.core) dot(it, colors.body) }
    shot.pixels.forEach { if (it.core) dot(it, colors.core) }
}

private const val FLASH_ALPHA = 0.45f
