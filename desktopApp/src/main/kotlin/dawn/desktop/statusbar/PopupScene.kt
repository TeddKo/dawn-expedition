package dawn.desktop.statusbar

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dawn.core.SPRITE_SIZE
import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.desktop.ui.SCENE_HEIGHT
import dawn.desktop.ui.SCENE_WIDTH

private const val BAR_TOP = 66
private const val BOSS_BAR_LEFT = 8
private const val BOSS_BAR_WIDTH = 80
private const val BOSS_BAR_TOP = 4
private const val BORDER_RADIUS = 6f
private const val FEET = 30f
private const val DRAINED_SATURATION = 0.45f
private const val DRAINED_LIGHT = 0.85f
private const val DIGIT_WIDTH = 4
private const val UNSEEN_TOP = 3
private const val HOLY_TOP = 4f

internal val glowColors =
    mapOf(
        Glow.Flame to Color(0xFFF26A2C),
        Glow.FlameCore to Color(0xFFFFD36B),
        Glow.Ember to Color(0xFFFFB050),
        Glow.Spark to Color(0xFFFFFFFF),
        Glow.Light to Color(0xFFFFF0B0),
        Glow.Steam to Color(0xB0E8F8FF),
        Glow.Sleep to Color(0xFFDCE4FF),
        Glow.Sweat to Color(0xFF7FD4FF),
        Glow.SweatEdge to Color(0xFF14101E),
        Glow.Shield to Color(0xFF8CE8FF),
        Glow.Poison to Color(0xFFB4F040),
        Glow.Blood to Color(0xFFE0303A),
    )

private val sceneSize = IntSize(SCENE_WIDTH, SCENE_HEIGHT)
private val wideScenes = SceneCache()
private val wideFronts = SceneCache()
private const val ROW_SPLIT = (GROUND + BACK_GROUND) / 2
private const val SMALL_BAR = 16
private const val BACK_BAR_GAP = 3
private const val FLASH_TINT = 0.15f

/** 적이 맞을 때 잠깐 덧입히는 옅은 흰빛. 그림의 모양은 남음. */
internal val hitTint = ColorFilter.tint(Color.White.copy(alpha = FLASH_TINT))
private val around = listOf(IntOffset(-1, 0), IntOffset(1, 0), IntOffset(0, -1), IntOffset(0, 1))

/** 지친 빛. 색을 조금만 남기고 어둡게 낮춰 회색 덩어리로 보이지 않게 함. */
internal val drained by lazy {
    val matrix = ColorMatrix().apply { setToSaturation(DRAINED_SATURATION) }
    matrix *= ColorMatrix().apply { setToScale(DRAINED_LIGHT, DRAINED_LIGHT, DRAINED_LIGHT, 1f) }
    ColorFilter.colorMatrix(matrix)
}

/** 팝업의 164x72 장면 한 프레임. 뒤에서부터 배경, 적, 원정대, 앞 그림, 효과, 막대 순서. */
internal fun DrawScope.drawPopupScene(
    picture: StatusBarPicture,
    frame: Int,
    hour: Int,
    // 부른 쪽이 이미 계산했으면 다시 계산하지 않음.
    shot: SceneShot = shotOf(picture, frame, hour),
) {
    val back = wideScenes.load(shot.backdrop)
    val tint = replayed(picture)?.let { tintOfReel(picture, it) }
    listOf(-shot.scroll, back.width - shot.scroll).forEach {
        drawImage(back, topLeft = Offset(it.toFloat(), 0f), colorFilter = tint)
    }
    val effects = shot.fx.map { it.fx.tone to fxShotOf(it.fx, it.frame, it.from, it.to, sceneSize) }
    val shake = effects.fold(IntOffset.Zero) { sum, (_, effect) -> sum + effect.shake }
    effects.forEach { (tone, effect) -> drawFxFlash(effect, tone) }
    translate(shake.x.toFloat(), shake.y.toFloat()) {
        val cast = picture.cast
        val (behind, ahead) = drawOrder(shot)
        behind.forEach { drawCharacter(spriteOf(cast[it].sprite), shot.party[it], picture, cast[it].look) }
        shot.foes.forEach { drawFoe(it) }
        ahead.forEach { drawCharacter(spriteOf(cast[it].sprite), shot.party[it], picture, cast[it].look) }
    }
    shot.front?.let { drawImage(wideFronts.load(it)) }
    shot.dots.forEach {
        drawRect(
            glowColors.getValue(it.glow),
            Offset(it.x.toFloat(), it.y.toFloat()),
            Size(it.width.toFloat(), it.height.toFloat()),
        )
    }
    effects.forEach { (tone, effect) -> drawFx(effect, tone) }
    shot.damages.forEach { drawDamage(it) }
    if (shot.unseen > 0) drawUnseen(shot.unseen)
    shot.gauges.forEach { drawGauge(it) }
    if (picture.activity != Activity.Retired && shot.gauges.isEmpty()) {
        val cast = picture.cast
        shot.homes.forEachIndexed { i, home ->
            val back = home.y < ROW_SPLIT
            val top = if (back) home.y - BACK_BAR_GAP else BAR_TOP
            if (cast.size <= 2) {
                drawHealth(home.x + 2, top, cast[i].look)
            } else {
                drawHealth(home.x + (SPRITE_SIZE - SMALL_BAR) / 2, top, cast[i].look, SMALL_BAR)
            }
        }
    }
    val bossHp =
        shot.bossHp ?: picture.bossHp.takeIf { picture.activity == Activity.BossFight && shot.gauges.isEmpty() }
    if (bossHp != null && shot.foes.isNotEmpty()) {
        drawBar(BOSS_BAR_LEFT, BOSS_BAR_TOP, BOSS_BAR_WIDTH, bossHp, IconColors.bossHp)
        drawRoundRect(
            IconColors.boss,
            Offset(0.5f, 0.5f),
            Size(size.width - 1f, size.height - 1f),
            CornerRadius(BORDER_RADIUS),
            Stroke(1f),
        )
    }
    if (picture.acting) drawFlag(size.width.toInt())
}

/**
 * 적보다 먼저 그릴 캐릭터와 나중에 그릴 캐릭터.
 *
 * 뒷줄, 적, 앞줄 순서이고 같은 줄에서는 왼쪽 캐릭터를 나중에 그려 오른쪽을 보는 얼굴이 남음.
 * 쓰러진 캐릭터는 먼저, 지금 동작을 하는 캐릭터는 맨 나중.
 */
internal fun drawOrder(shot: SceneShot): Pair<List<Int>, List<Int>> {
    val order =
        shot.party.indices.sortedWith(
            compareBy<Int> { !shot.party[it].down }
                .thenByDescending { if (shot.homes.size > 2) -shot.homes[it].x else it },
        )
    val acting = shot.acting?.takeIf { it in shot.party.indices }
    val (behind, ahead) = order.filter { it != acting }.partition { shot.homes[it].y < ROW_SPLIT }
    return behind to ahead + listOfNotNull(acting)
}

/** 흰 테두리를 두른 캐릭터. 쓰러진 캐릭터는 바랜 색, 지친 캐릭터는 눈을 감은 칸. */
private fun DrawScope.drawCharacter(
    sprite: ImageBitmap,
    pose: Pose,
    picture: StatusBarPicture,
    look: ActorLook,
) {
    val down = pose.down || (picture.activity != Activity.Retired && look.level == HealthLevel.Down)
    val weary = look.level == HealthLevel.Tired || look.level == HealthLevel.Critical
    val frame = if (down || weary) EYES_CLOSED_FRAME else pose.frame
    val at = IntOffset(pose.x, pose.y)
    val half = SPRITE_SIZE / 2f
    val outline = ColorFilter.tint(if (look.halo) IconColors.halo else IconColors.outline)
    withTransform({
        scale(if (pose.flip) -1f else 1f, pose.squash, Offset(pose.x + half, pose.y + FEET))
        rotate(pose.turn, Offset(pose.x + half, pose.y + half))
    }) {
        around.forEach { drawFrame(sprite, frame, at + it, outline) }
        drawFrame(sprite, frame, at, drained.takeIf { down })
    }
}

private fun DrawScope.drawFoe(foe: Foe) {
    val sprite = spriteOf(foe.sprite)
    val at = IntOffset(foe.x, foe.y)
    val half = SPRITE_SIZE / 2f
    withTransform({
        if (foe.big) scale(2f, 2f, Offset(foe.x.toFloat(), foe.y.toFloat()))
        rotate(foe.turn, Offset(foe.x + half, foe.y + half))
        scale(1f, foe.squash, Offset(foe.x + half, foe.y + FEET))
    }) {
        val dark = ColorFilter.tint(IconColors.barEdge)
        around.forEach { drawFrame(sprite, foe.frame, at + it, dark) }
        drawFrame(sprite, foe.frame, at, drained.takeIf { foe.down })
        if (foe.flash) drawFrame(sprite, foe.frame, at, hitTint)
    }
}

/** 침대에 눕지 않아 보이지 않는 캐릭터의 수. */
private fun DrawScope.drawUnseen(count: Int) {
    val text = "+$count"
    val left = SCENE_WIDTH - text.length * DIGIT_WIDTH * 2 - 2
    around.forEach { drawPixelText(text, left + it.x, UNSEEN_TOP + it.y, IconColors.barEdge, dot = 2f) }
    drawPixelText(text, left, UNSEEN_TOP, IconColors.flag, dot = 2f)
}

/** 체력 막대와 그 아래 한 줄의 신성력. */
private fun DrawScope.drawGauge(gauge: Gauge) {
    drawBar(gauge.left, gauge.top, gauge.width, gauge.health, if (gauge.foe) IconColors.boss else IconColors.healthy)
    val energy = gauge.energy ?: return
    val at = Offset(gauge.left.toFloat(), gauge.top + HOLY_TOP)
    drawRect(IconColors.barEdge, at - Offset(1f, 0f), Size(gauge.width + 2f, 2f))
    drawRect(IconColors.holy, at, Size(gauge.width * energy.coerceIn(0f, 1f), 1f))
}

private fun damageText(damage: Damage) = (if (damage.heal) "+" else "") + amountText(damage.amount)

/** 숫자의 왼쪽 좌표. 그림 밖으로 나가지 않게 당김. */
internal fun damageLeft(damage: Damage): Int {
    val width = damageText(damage).length * DIGIT_WIDTH
    return (damage.x - width / 2).coerceIn(0, SCENE_WIDTH - width)
}

private fun DrawScope.drawDamage(damage: Damage) {
    val text = damageText(damage)
    val left = damageLeft(damage)
    around.forEach { drawPixelText(text, left + it.x, damage.y + it.y, IconColors.barEdge, dot = 1f) }
    drawPixelText(text, left, damage.y, if (damage.heal) IconColors.heal else IconColors.flag, dot = 1f)
}
