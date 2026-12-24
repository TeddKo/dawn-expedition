package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import dawn.core.SPRITE_SIZE
import dawn.core.usage.HealthLevel
import kotlin.math.abs

private const val DAMAGE_FRAMES = 3
private const val BOSS_WAVES = 5
private const val WARNING_AT = 16
private const val ULTIMATE_AT = 24
private const val COUNTER_DELAY = 2
private const val FLINCH = 3
private const val FLINCH_SQUASH = 0.9f
private const val REACH = 112
private const val DIGIT_HEIGHT = 6
private const val BIG_NUMBER_LEFT = 10
private const val BIG_NUMBER_TOP = 54
private const val BIG_NUMBER_RISE = 3

internal enum class Caster { Hero, Pet, Foe }

/** 지금 보이는 효과 하나. `frame`은 효과가 시작한 뒤의 프레임. */
internal data class FxCall(
    val fx: SkillFx,
    val frame: Int,
    val from: IntOffset,
    val to: IntOffset,
    val caster: Caster,
    val amount: Int = 0,
)

/** `actor`는 쓰는 쪽이나 맞는 쪽의 캐릭터 번호. */
private class Turn(
    val start: Int,
    val caster: Caster,
    val fx: SkillFx,
    val actor: Int = 0,
    val amount: Int = 0,
)

/**
 * `wave`번째 판의 `strike`번째 타격을 맡는 캐릭터. 쓰러진 캐릭터의 차례는 null.
 *
 * 셋부터는 쓰러지지 않은 캐릭터가 판을 넘어 차례로 맡음.
 */
internal fun strikerOf(
    levels: List<HealthLevel?>,
    strikes: Int,
    wave: Int,
    strike: Int,
): Int? {
    if (levels.size <= 2) return (strike % 2).takeIf { levels[it] != HealthLevel.Down }
    val alive = levels.indices.filter { levels[it] != HealthLevel.Down }
    return if (alive.isEmpty()) null else alive[(wave * strikes + strike) % alive.size]
}

/** 캐릭터마다 자기 차례 두 번에 한 번 기술. 자리마다 엇갈려 판마다 섞임. */
private fun skilled(
    levels: List<HealthLevel?>,
    strikes: Int,
    wave: Int,
    strike: Int,
    actor: Int,
): Boolean {
    if (levels.size <= 2) return (wave * ((strikes + 1 - actor) / 2) + strike / 2 + actor) % 2 == 1
    val alive = levels.indices.filter { levels[it] != HealthLevel.Down }
    val hit = wave * strikes + strike
    return (hit / alive.size + hit % alive.size) % 2 == 1
}

private fun actorOf(index: Int) = if (index == 0) Caster.Hero else Caster.Pet

/** 원정대와 적의 차례. 원정대는 타격 몇 번마다 기술. */
private fun turnsOf(
    picture: StatusBarPicture,
    fight: Encounter,
    wave: Int,
): List<Turn> {
    val cast = picture.cast
    val levels = cast.map { it.look.level }
    val base = wave * fight.period
    val party =
        (0 until fight.strikes).mapNotNull { i ->
            val actor = strikerOf(levels, fight.strikes, wave, i) ?: return@mapNotNull null
            val set = skillsOf(cast[actor].sprite)
            val skill = skilled(levels, fight.strikes, wave, i, actor)
            val amount = (11 + (wave * 17 + i * 7) % 29) * if (skill) 3 else 1
            Turn(
                base + fight.approach + i * fight.strike,
                actorOf(actor),
                if (skill) set.skill else set.basic,
                actor,
                amount,
            )
        }
    val counter = base + fight.approach + fight.strike + COUNTER_DELAY
    val target = wave % cast.size
    val enemy =
        when {
            !fight.boss -> {
                val set = skillsOf(foeSpriteOf(picture.stage, fight, wave, 0))
                listOf(Turn(counter, Caster.Foe, if (wave % 2 == 0) set.basic else set.skill, target))
            }

            wave % BOSS_WAVES == 0 -> {
                listOf(Turn(counter, Caster.Foe, bossSkillsOf(bossSpriteOf(picture.stage)).basic, target))
            }

            else -> {
                emptyList()
            }
        }
    return party + enemy
}

/** 보스의 예고와 필살기. 한 바퀴는 ${BOSS_WAVES}번의 판. */
private fun ultimateOf(
    picture: StatusBarPicture,
    fight: Encounter,
    frame: Int,
): List<Turn> {
    if (!fight.boss) return emptyList()
    val base = frame / (fight.period * BOSS_WAVES) * (fight.period * BOSS_WAVES)
    return listOf(
        Turn(base + WARNING_AT, Caster.Foe, bossWarning),
        Turn(base + ULTIMATE_AT, Caster.Foe, bossSkillsOf(bossSpriteOf(picture.stage)).skill),
    )
}

/** 보스의 필살기와 겹치는 원정대의 공격. 중간에 끊기지 않게 처음부터 내지 않음. */
private fun silenced(
    picture: StatusBarPicture,
    fight: Encounter,
    turn: Turn,
): Boolean {
    if (!fight.boss) return false
    val last = turn.start + fxFrames(turn.fx.size) - 1
    return listOf(turn.start, last).any { at ->
        ultimateOf(picture, fight, at)
            .drop(1)
            .any { turn.start < it.start + fxFrames(it.fx.size) && last >= it.start }
    }
}

/** 적이 쓰러지거나 다음 적이 오는 동안에도 기술이 맞을 자리. */
private fun fallen(
    shot: SceneShot,
    fight: Encounter,
): Foe? = if (fight.boss) shot.foes.firstOrNull() else Foe("", FOE_HOME, turn = 1f)

private fun centre(pose: Pose) = IntOffset(pose.x + SPRITE_SIZE / 2, pose.y + SPRITE_SIZE / 2)

private fun centre(foe: Foe): IntOffset {
    val half = if (foe.big) SPRITE_SIZE else SPRITE_SIZE / 2
    return IntOffset(foe.x + half, foe.y + half)
}

private fun impactAt(fx: SkillFx) = fxFrames(fx.size) / 4 * 2

/**
 * 전투 장면에 효과, 반격, 피해 숫자를 입힌 것.
 *
 * 다가가지 않는 모양의 공격은 제자리에서 반동만 줌. 지키고 낫게 하는 기술은 쓴 쪽에 나타남.
 */
internal fun fought(
    picture: StatusBarPicture,
    shot: SceneShot,
    frame: Int,
    fight: Encounter,
): SceneShot {
    val standing = shot.foes.filter { it.turn == 0f }.minByOrNull { it.x }
    val struck = standing?.takeIf { it.x <= REACH } ?: fallen(shot, fight) ?: return shot
    val wave = frame / fight.period
    val ultimate = bossSkillsOf(bossSpriteOf(picture.stage)).skill
    val big = ultimateOf(picture, fight, frame).filter { frame - it.start in 0 until fxFrames(it.fx.size) }
    val turns =
        listOf(wave - 1, wave)
            .filter { it >= 0 }
            .flatMap { turnsOf(picture, fight, it) }
            .filter { frame - it.start in 0 until fxFrames(it.fx.size) }
            .filterNot { it.caster != Caster.Foe && silenced(picture, fight, it) } + big
    val sets = picture.cast.map { skillsOf(it.sprite) }
    val party =
        shot.party
            .mapIndexed { i, pose ->
                val home = shot.homes[i]
                if (sets[i].basic.melee) pose else pose.copy(x = home.x, y = if (i == 0) pose.y else home.y)
            }.toMutableList()
    val damages = mutableListOf<Damage>()
    var flash = false
    val calls =
        turns.map { turn ->
            val local = frame - turn.start
            val mine = turn.caster != Caster.Foe
            val home = shot.homes[turn.actor]
            if (mine && !turn.fx.melee && local < fight.strike) {
                val recoil = if (local == 0) -2 else 2
                party[turn.actor] =
                    party[turn.actor].copy(x = home.x + recoil, y = if (turn.actor == 0) party[0].y else home.y)
            }
            val from = if (mine) centre(home) else centre(struck)
            val to =
                when {
                    turn.fx.supportive -> from
                    mine -> centre(struck)
                    else -> centre(home)
                }
            val since = local - impactAt(turn.fx)
            if (mine && !turn.fx.supportive && since in 0 until DAMAGE_FRAMES) {
                // 큰 보스의 숫자는 얼굴 아래에서 떠오르고 겹치면 아래로 쌓음.
                val step = if (struck.big) DIGIT_HEIGHT else -DIGIT_HEIGHT
                var top = if (struck.big) BIG_NUMBER_TOP - since * BIG_NUMBER_RISE else 34 - since * 4
                while (damages.any { abs(it.y - top) < DIGIT_HEIGHT }) top += step
                val left = if (struck.big) struck.x + BIG_NUMBER_LEFT else to.x
                damages += Damage(left, top, turn.amount.toLong())
                flash = flash || since == 0
            }
            if (!mine && turn.fx != bossWarning && !turn.fx.supportive && since in 0..1) {
                val hit = if (turn.fx == ultimate) party.indices else turn.actor..turn.actor
                hit.forEach { party[it] = party[it].copy(x = party[it].x - FLINCH, squash = FLINCH_SQUASH) }
            }
            FxCall(turn.fx, local, from, to, turn.caster, turn.amount)
        }
    return shot.copy(
        party = party.map { it.copy(x = it.x.coerceAtLeast(0)) },
        foes = shot.foes.map { it.copy(flash = flash && it.turn == 0f && it.x == struck.x) },
        damages = damages,
        fx = calls,
        acting = turns.filter { it.caster != Caster.Foe }.maxByOrNull { it.start }?.actor,
    )
}
