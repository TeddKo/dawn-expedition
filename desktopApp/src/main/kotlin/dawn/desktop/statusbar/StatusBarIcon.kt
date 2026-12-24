package dawn.desktop.statusbar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dawn.core.SPRITE_SIZE
import dawn.core.statusbar.Activity
import dawn.core.statusbar.sceneOf
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import org.jetbrains.skia.Image
import java.util.Collections
import kotlin.math.ceil

/**
 * 상태바 그림 하나에 필요한 값. `number`와 `numberLevel`은 옆에 쓰는 남은 비율과 그 단계.
 *
 * 리타이어 중에는 숫자 자리에 `timeLeft`를 쓰고 `rest`의 창에 맞는 장면을 그림.
 */
data class StatusBarPicture(
    val activity: Activity,
    val frame: Int,
    val number: Int?,
    val dark: Boolean,
    val hero: ActorLook,
    val pet: ActorLook,
    val bossHp: Float = 1f,
    val numberLevel: HealthLevel? = pet.level,
    val stage: Int = 1,
    val rest: LimitWindow = LimitWindow.Session,
    val timeLeft: String = "",
    val tool: Tool = Tool.Claude,
    val acting: Boolean = false,
    val others: List<PartyActor> = emptyList(),
    val second: PartyActor? = null,
    /** 만든 원정대장과 환수의 그림 이름. null이면 [tool]의 임시 모습. */
    val sprites: Pair<String, String>? = null,
    /** 마지막 전투 기록. 쉬지 않는 활동에서 이 전투를 되풀이해 보임. */
    val reel: Reel? = null,
    /** 둘째 자리에 선 캐릭터의 원정대 순서. */
    val slot: Int = 1,
)

/** 원정대장이 아닌 캐릭터의 그림 이름과 겉모습. */
data class PartyActor(
    val sprite: String,
    val look: ActorLook,
)

/** 장면에 서는 캐릭터. 0번이 원정대장, 1번이 환수나 상태바의 둘째 자리에 선 캐릭터. */
internal val StatusBarPicture.cast: List<PartyActor>
    get() {
        val (leader, companion) = sprites ?: spriteKeysOf(tool)
        return listOf(PartyActor(leader, hero), second ?: PartyActor(companion, pet)) + others
    }

/** 캐릭터 하나의 겉모습. `health`는 0에서 1 사이의 남은 기력, 모르면 null. */
data class ActorLook(
    val health: Float?,
    val level: HealthLevel?,
    val halo: Boolean,
)

/** macOS용 그림 크기. 메뉴 막대의 18pt 높이가 Retina에서 36px인 데 맞춘 값. */
val WideIconSize = IntSize(120, 36)

/** Windows용 그림 크기. */
val SquareIconSize = IntSize(32, 32)

internal object IconColors {
    val boss = Color(0xFFD63C42)
    val healthy = Color(0xFF34B45A)
    val tired = Color(0xFFF08C1E)
    val critical = Color(0xFFE0303A)
    val halo = Color(0xFF28AAF0)
    val bossHp = Color(0xFFFFF0F0)
    val track = Color(0xFFBEC3CD)
    val barEdge = Color(0xFF14101E)
    val flag = Color(0xFFFFD23C)
    val outline = Color(0xFFEEF0F6)
    val inkOnLight = Color(0xFF22242C)
    val inkOnDark = Color.White
    val alertOnLight = Color(0xFFC8232D)
    val alertOnDark = Color(0xFFFF6E6E)
    val holy = Color(0xFF6FD6FF)
    val heal = Color(0xFF8CFF9A)
}

private const val PET_LEFT = 34
private const val STAGE_WIDTH = 68
private const val BAR_HEIGHT = 3
private const val SQUARE_CROP = 18
private const val CORNER = 2
internal const val EYES_CLOSED_FRAME = 3
private const val FLAG_INSET = 7
private const val FLAG_TOP = 2
private const val TIME_LEFT = 69
private const val PERCENT_LEFT = 70
private const val TEXT_TOP = 10
private const val LIGHT_ALPHA = 0.55f

private val flagRows = listOf("#####", "#####", "#####", "#....", "#....", "#....")

/** 도구의 원정대장과 환수 그림 이름. 캐릭터를 만들기 전의 임시 모습. */
internal fun spriteKeysOf(tool: Tool): Pair<String, String> =
    when (tool) {
        Tool.Claude -> "archer-f2a" to "kkamu-2"
        Tool.Codex -> "mage-m2a" to "dubi-2"
        Tool.Kimi -> "bard-f2a" to "moa-2"
        Tool.Grok -> "rogue-m2a" to "kiri-2"
        Tool.Copilot -> "priest-f2a" to "nuri-2"
    }

/** 남겨 두는 동작 그림의 수. 한 장이 128x32, 16KB. */
internal const val SPRITE_CACHE = 32

private val sprites =
    Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(SPRITE_CACHE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>) = size > SPRITE_CACHE
        },
    )

internal val cachedSprites get() = sprites.size

/** 처음 그릴 때 읽고 최근에 쓴 것만 남기는 동작 그림. */
internal fun spriteOf(key: String): ImageBitmap = sprites.getOrPut(key) { loadSprite(spritePath(key)) }

/** 마지막으로 그린 그림 하나만 남기는 배경 캐시. */
internal class SceneCache {
    private var last: Pair<String, ImageBitmap>? = null

    fun load(key: String): ImageBitmap =
        last?.takeIf { it.first == key }?.second
            ?: loadSprite("/scenes/$key.png").also { last = key to it }
}

private val backScenes = SceneCache()
private val frontScenes = SceneCache()

internal fun loadSprite(path: String): ImageBitmap {
    val stream = checkNotNull(StatusBarPicture::class.java.getResourceAsStream(path)) { "그림 없음: $path" }
    return Image.makeFromEncoded(stream.use { it.readBytes() }).toComposeImageBitmap()
}

@Composable
fun WideStatusBarIcon(picture: StatusBarPicture) = Canvas(Modifier.fillMaxSize()) { drawWideIcon(picture) }

@Composable
fun SquareStatusBarIcon(picture: StatusBarPicture) = Canvas(Modifier.fillMaxSize()) { drawSquareIcon(picture) }

internal fun DrawScope.drawWideIcon(
    full: StatusBarPicture,
    shot: IconShot = iconShotOf(full, wideStage),
) {
    val picture = slotted(full)
    val retired = picture.activity == Activity.Retired
    val bossHp = drawScene(picture, wideStage, WideIconSize.height, crop = 0, shot)
    if (bossHp != null) {
        drawBar(3, SPRITE_SIZE, STAGE_WIDTH - 6, bossHp, IconColors.bossHp)
    } else if (!retired) {
        drawHealth(2, SPRITE_SIZE, picture.hero)
        drawHealth(PET_LEFT + 2, SPRITE_SIZE, picture.pet)
    }
    if (bossHp != null) drawBorder(STAGE_WIDTH, WideIconSize.height)
    if (picture.acting) drawFlag(STAGE_WIDTH)
    if (retired) {
        drawPixelText(picture.timeLeft, TIME_LEFT, TEXT_TOP, inkColor(picture))
    } else {
        drawPixelText(percentText(picture.number), PERCENT_LEFT, TEXT_TOP, inkColor(picture))
    }
}

internal fun DrawScope.drawSquareIcon(
    picture: StatusBarPicture,
    shot: IconShot = iconShotOf(picture, squareStage),
) {
    val retired = picture.activity == Activity.Retired
    val crop = if (retired) PET_LEFT else SQUARE_CROP
    val bossHp = drawScene(picture, squareStage, SquareIconSize.height, crop, shot)
    if (bossHp != null) {
        drawBar(2, SPRITE_SIZE - BAR_HEIGHT - 1, SPRITE_SIZE - 4, bossHp, IconColors.bossHp)
    } else if (!retired) {
        drawHealth(2, SPRITE_SIZE - BAR_HEIGHT - 1, picture.pet)
    }
    if (bossHp != null) drawBorder(SquareIconSize.width, SquareIconSize.height)
    if (picture.acting) drawFlag(SquareIconSize.width)
}

/** 배경, 캐릭터, 적, 효과를 그림 너비 안에 그림. 막대와 숫자는 그 위에 따로 그림. 보스전이면 보스 체력. */
private fun DrawScope.drawScene(
    picture: StatusBarPicture,
    stage: IconStage,
    height: Int,
    crop: Int,
    shot: IconShot,
): Float? {
    val reel = replayed(picture)
    val back = reel?.let { sceneOfReel(picture, it) } ?: sceneOf(picture.activity, picture.stage, picture.rest)
    val bossHp = shot.bossHp ?: picture.bossHp.takeIf { picture.activity == Activity.BossFight && reel == null }
    val scene = IntSize(stage.width, height)
    val effects = shot.fx.map { it.fx.tone to fxShotOf(it.fx, it.frame, it.from, it.to, scene) }
    val shake = effects.fold(IntOffset.Zero) { sum, (_, effect) -> sum + effect.shake }
    val corners =
        Path().apply {
            for (inset in 0..CORNER) {
                addRect(
                    Rect(
                        inset.toFloat(),
                        (CORNER - inset).toFloat(),
                        (stage.width - inset).toFloat(),
                        (height - CORNER + inset).toFloat(),
                    ),
                )
            }
        }
    val retired = picture.activity == Activity.Retired
    val square = stage === squareStage
    val cast = picture.cast
    val leader = spriteOf(cast[0].sprite)
    val second = spriteOf(cast[1].sprite)
    clipPath(corners) {
        val image = backScenes.load(back)
        val shift = (crop + shot.scroll) % STAGE_WIDTH
        val tint = reel?.let { tintOfReel(picture, it) }
        listOf(-shift, STAGE_WIDTH - shift).forEach {
            drawImage(image, topLeft = Offset(it.toFloat(), 0f), colorFilter = tint)
        }
        shot.back.forEach { drawDot(it) }
        effects.forEach { (tone, effect) -> drawFxFlash(effect, tone) }
        translate(shake.x.toFloat(), shake.y.toFloat()) {
            val lead = { if (!square) drawActor(leader, shot.hero, picture, picture.hero) }
            val crowded = bossHp != null
            if (crowded) lead()
            drawActor(second, shot.pet, picture, picture.pet)
            if (!crowded) lead()
            shot.foe?.let { drawSmallFoe(it, stage.foeSide) }
        }
        if (retired) {
            val front = frontScenes.load(sceneOf(picture.activity, picture.stage, picture.rest) + "-front")
            drawImage(front, topLeft = Offset(-crop.toFloat(), shot.frontDrop.toFloat()))
        }
        shot.dots.forEach { drawDot(it) }
        effects.forEach { (tone, effect) -> drawFx(effect, tone) }
        shot.damages.forEach { drawNumber(it, stage.width) }
    }
    return bossHp
}

/** 작은 그림의 피해와 회복 숫자. 그림 밖으로 나가지 않게 당김. */
private fun DrawScope.drawNumber(
    damage: Damage,
    width: Int,
) {
    val text = (if (damage.heal) "+" else "") + amountText(damage.amount)
    val size = text.length * 8 - 2
    val left = (damage.x - size / 2).coerceIn(1, (width - size - 1).coerceAtLeast(1))
    // 네 방향으로 옮겨 그리는 것과 같은 테두리를 두 번에 그림.
    listOf(Offset(1f, 0f), Offset(0f, 1f)).forEach {
        drawPixelText(text, left, damage.y, IconColors.barEdge, dot = 2f, spread = it)
    }
    drawPixelText(text, left, damage.y, if (damage.heal) IconColors.heal else IconColors.flag, dot = 2f)
}

private fun DrawScope.drawDot(dot: Dot) =
    drawRect(
        glowColors.getValue(dot.glow),
        Offset(dot.x.toFloat(), dot.y.toFloat()),
        Size(dot.width.toFloat(), dot.height.toFloat()),
        alpha = if (dot.glow == Glow.Light) LIGHT_ALPHA else 1f,
    )

private val around = listOf(IntOffset(-1, 0), IntOffset(1, 0), IntOffset(0, -1), IntOffset(0, 1))

/** 어두운 테두리를 두른 적. `big`이 아니면 절반 크기. */
private fun DrawScope.drawSmallFoe(
    foe: Foe,
    smallSide: Int,
) {
    val sprite = spriteOf(foe.sprite)
    val side = if (foe.big) SPRITE_SIZE else smallSide

    fun part(
        offset: IntOffset,
        filter: ColorFilter?,
    ) = drawImage(
        image = sprite,
        srcOffset = IntOffset(foe.frame * SPRITE_SIZE, 0),
        srcSize = IntSize(SPRITE_SIZE, SPRITE_SIZE),
        dstOffset = offset,
        dstSize = IntSize(side, side),
        colorFilter = filter,
        filterQuality = FilterQuality.None,
    )
    val at = IntOffset(foe.x, foe.y)
    val dark = ColorFilter.tint(IconColors.barEdge)
    withTransform({ scale(1f, foe.squash, Offset(foe.x + side / 2f, foe.y + side.toFloat())) }) {
        around.forEach { part(at + it, dark) }
        part(at, drained.takeIf { foe.down })
        if (foe.flash) part(at, hitTint)
    }
}

private fun inkColor(picture: StatusBarPicture): Color =
    if (picture.numberLevel == HealthLevel.Critical || picture.numberLevel == HealthLevel.Down) {
        if (picture.dark) IconColors.alertOnDark else IconColors.alertOnLight
    } else {
        if (picture.dark) IconColors.inkOnDark else IconColors.inkOnLight
    }

/** 임시 원정대장을 알리는 장면 오른쪽 위의 깃발. */
internal fun DrawScope.drawFlag(width: Int) {
    val dots =
        flagRows.flatMapIndexed { y, row ->
            row.indices.filter { row[it] == '#' }.map { x ->
                Offset((width - FLAG_INSET + x).toFloat(), (FLAG_TOP + y).toFloat())
            }
        }
    val around = listOf(Offset(-1f, 0f), Offset(1f, 0f), Offset(0f, -1f), Offset(0f, 1f))
    dots.forEach { dot -> around.forEach { drawRect(IconColors.barEdge, dot + it, Size(1f, 1f)) } }
    dots.forEach { drawRect(IconColors.flag, it, Size(1f, 1f)) }
}

private fun DrawScope.drawBorder(
    width: Int,
    height: Int,
) {
    fun dot(
        x: Int,
        y: Int,
        w: Int = 1,
        h: Int = 1,
    ) = drawRect(IconColors.boss, Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))
    dot(CORNER, 0, w = width - CORNER * 2)
    dot(CORNER, height - 1, w = width - CORNER * 2)
    dot(0, CORNER, h = height - CORNER * 2)
    dot(width - 1, CORNER, h = height - CORNER * 2)
    listOf(1, width - 2).forEach { x -> listOf(1, height - 2).forEach { y -> dot(x, y) } }
}

/** 흰 테두리를 두른 캐릭터. 쓰러진 캐릭터는 바랜 색, 지친 캐릭터는 눈을 감은 칸. */
private fun DrawScope.drawActor(
    sprite: ImageBitmap,
    pose: Pose,
    picture: StatusBarPicture,
    look: ActorLook,
) {
    val down = pose.down || (picture.activity != Activity.Retired && look.level == HealthLevel.Down)
    val weary = look.level == HealthLevel.Tired || look.level == HealthLevel.Critical
    val frame = if (weary) EYES_CLOSED_FRAME else pose.frame
    val at = IntOffset(pose.x, pose.y)
    val outline = ColorFilter.tint(if (look.halo) IconColors.halo else IconColors.outline)
    val pivot = Offset(pose.x + SPRITE_SIZE / 2f, SPRITE_SIZE.toFloat())
    withTransform({
        scale(if (pose.flip) -1f else 1f, pose.squash, pivot)
        rotate(pose.turn, Offset(pose.x + SPRITE_SIZE / 2f, pose.y + SPRITE_SIZE / 2f))
    }) {
        around.forEach { drawFrame(sprite, frame, at + it, outline) }
        drawFrame(sprite, frame, at, drained.takeIf { down })
    }
}

internal fun DrawScope.drawHealth(
    left: Int,
    top: Int,
    look: ActorLook,
    width: Int = SPRITE_SIZE - 4,
) {
    val health = look.health ?: return
    val color =
        when (look.level) {
            HealthLevel.Tired -> IconColors.tired
            HealthLevel.Critical, HealthLevel.Down -> IconColors.critical
            HealthLevel.Healthy, null -> IconColors.healthy
        }
    drawBar(left, top, width, health, color)
}

internal fun DrawScope.drawFrame(
    sprite: ImageBitmap,
    frame: Int,
    offset: IntOffset,
    filter: ColorFilter?,
) = drawImage(
    image = sprite,
    srcOffset = IntOffset(frame * SPRITE_SIZE, 0),
    srcSize = IntSize(SPRITE_SIZE, SPRITE_SIZE),
    dstOffset = offset,
    colorFilter = filter,
    filterQuality = FilterQuality.None,
)

internal fun DrawScope.drawBar(
    left: Int,
    top: Int,
    width: Int,
    ratio: Float,
    color: Color,
) {
    val offset = Offset(left.toFloat(), top.toFloat())
    drawRect(IconColors.barEdge, offset - Offset(1f, 0f), Size(width + 2f, BAR_HEIGHT.toFloat()))
    drawRect(IconColors.barEdge, offset - Offset(0f, 1f), Size(width.toFloat(), BAR_HEIGHT + 2f))
    drawRect(IconColors.track, offset, Size(width.toFloat(), BAR_HEIGHT.toFloat()))
    drawRect(color, offset, Size(ceil(width * ratio.coerceIn(0f, 1f)), BAR_HEIGHT.toFloat()))
}
