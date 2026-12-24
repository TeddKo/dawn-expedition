package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import dawn.core.SPRITE_SIZE
import dawn.desktop.ui.SCENE_WIDTH

private const val BOSS_X = 98
private const val BOSS_Y = 2
private const val WALK_SPEED = 2
private const val FRONT_BAR = 66
private const val BACK_BAR = 3
private const val FOE_BAR_TOP = 2
private const val SMALL_BAR = 16
private const val FOE_BAR = 20
private const val DUEL_BAR = 13
private const val FLINCH = 3
private const val DIGIT_GAP = 6
private const val BOSS_NUMBER_LEFT = 10
private const val BOSS_NUMBER_TOP = 54
private const val BOSS_NUMBER_RISE = 3
private const val CHEER = 8
private val foeSeats = listOf(IntOffset(96, GROUND), IntOffset(132, GROUND), IntOffset(114, BACK_GROUND))
private val reach = listOf(0.6f, 1f, 1f, 0.4f)
private val hop = listOf(0, -3, -6, -3)

/** 머리 위나 발아래의 전투 막대. [energy]는 신성력이 없으면 null. */
internal data class Gauge(
    val left: Int,
    val top: Int,
    val width: Int,
    val health: Float,
    val energy: Float? = null,
    val foe: Boolean = false,
)

/** 되풀이 안의 지금. 동작 중이 아니면 [beat]는 -1. */
internal data class ReelTime(
    val at: Int,
    val beat: Int,
    val step: Int,
) {
    val intro get() = at < REEL_INTRO
}

internal fun Reel.timeOf(frame: Int): ReelTime {
    val at = frame.mod(length)
    val past = at - REEL_INTRO
    val beat = if (past >= 0 && past / BEAT_FRAMES < beats.size) past / BEAT_FRAMES else -1
    return ReelTime(at, beat, past.mod(BEAT_FRAMES))
}

internal val Reel.outroStart get() = REEL_INTRO + beats.size * BEAT_FRAMES

/** 지금 보이는 체력과 신성력. 동작의 첫 프레임은 맞기 전 값. */
internal fun Reel.vitalsAt(time: ReelTime): ReelBeat {
    if (time.intro) return start
    if (time.beat < 0) return beats.lastOrNull() ?: start
    return if (time.step > 0) beats[time.beat] else beats.getOrNull(time.beat - 1) ?: start
}

/** 지금 효과를 그릴 동작과 그 뒤 프레임. */
internal fun Reel.castsAt(time: ReelTime): List<Pair<ReelBeat, Int>> =
    beats.indices
        .map { beats[it] to time.at - REEL_INTRO - it * BEAT_FRAMES }
        .filter { (beat, local) -> local >= 0 && local < fxFrames(beat.fx.size) }

/** 전투 한 판을 팝업 장면으로. */
internal fun reelShot(
    picture: StatusBarPicture,
    reel: Reel,
    frame: Int,
): SceneShot {
    val time = reel.timeOf(frame)
    val now = reel.vitalsAt(time)
    val beat = reel.beats.getOrNull(time.beat)
    val duel = reel.foes.size > foeSeats.size
    val formation = if (duel) duelPartyOf(reel.party.size) else formationOf(reel.party.size)
    val seats = if (duel) duelFoesOf(reel.foes.size) else foeSeats
    val breath = time.at / 2 % 2
    val outro = !time.intro && time.beat < 0

    fun down(unit: Int) = now.health[unit] <= 0f
    val falls = (reel.party + reel.foes).associateWith { reel.fallOf(it, time) }
    val bossFoe = reel.boss && reel.foes.size == 1

    // 다가오는 동안은 화면 밖에서 제자리로.
    val coming = if (time.intro) (REEL_INTRO - time.at) * (SCENE_WIDTH - FOE_HOME) / REEL_INTRO else 0
    val homes =
        reel.foes.indices.map { i ->
            if (bossFoe) IntOffset(BOSS_X, BOSS_Y) else seats[i]
        }
    val targets = beat?.hits.orEmpty().map { it.target }

    fun foePose(index: Int): Foe {
        val unit = reel.foes[index]
        val home = homes[index]
        val lunge = if (beat?.actor == unit && time.step in 1..2) -5 else 0
        val struck = unit in targets && time.step in 1..2
        val foe =
            Foe(
                reel.sprites[unit],
                home.x + coming + lunge + if (struck) 4 else 0,
                home.y + if (bossFoe && !down(unit)) breath else 0,
                frame = breath,
                flash = struck && time.step == 1,
                big = bossFoe,
            )
        return if (down(unit)) foe.sunk(falls.getValue(unit).age) else foe
    }
    val foes = reel.foes.indices.map(::foePose)

    fun centreOf(unit: Int): IntOffset {
        val party = reel.party.indexOf(unit)
        if (party >= 0) return formation[party] + IntOffset(SPRITE_SIZE / 2, SPRITE_SIZE / 2)
        val foe = reel.foes.indexOf(unit)
        val half = if (bossFoe) SPRITE_SIZE else SPRITE_SIZE / 2
        return homes[foe.coerceAtLeast(0)] + IntOffset(half, half)
    }
    val struckFoe = targets.firstOrNull { it in reel.foes }?.let { homes[reel.foes.indexOf(it)].x }
    val poses =
        reel.party.mapIndexed { i, unit ->
            val home = formation[i]
            val monster = isMonster(picture.cast[i.coerceAtMost(picture.cast.lastIndex)].sprite)
            val fall = falls.getValue(unit)
            when {
                time.intro -> {
                    Pose(home.x, home.y - (time.at + i) / 2 % 2, (time.at + i) / 2 % 2, monster)
                }

                fall.down -> {
                    downPose(home, monster, fall.age, breath)
                }

                fall.rising -> {
                    risingPose(home, monster)
                }

                // 한 번 뛰고 자세를 잡은 채 섬.
                outro && reel.won -> {
                    val since = time.at - reel.outroStart
                    val lift = if (since < CHEER) hop[since % hop.size] else -1
                    Pose(home.x, home.y + lift, breath, monster)
                }

                else -> {
                    val acting = beat?.actor == unit && beat.fx.melee && !beat.fx.supportive && struckFoe != null
                    val near = if (acting) reach[time.step] else 0f
                    val to = (struckFoe ?: home.x) - SPRITE_SIZE * 3 / 4
                    val flinch = if (unit in targets && beat?.actor in reel.foes && time.step in 1..2) FLINCH else 0
                    Pose(home.x + ((to - home.x) * near).toInt() - flinch, home.y, (time.at / 2 + i) % 2, monster)
                }
            }
        }
    val damages = mutableListOf<Damage>()
    if (beat != null && time.step > 0) {
        for (hit in beat.hits.distinctBy { it.target }) {
            val total = beat.hits.filter { it.target == hit.target && it.heal == hit.heal }.sumOf { it.amount }
            // 큰 보스의 숫자는 얼굴 아래에서 떠오름.
            val onBoss = bossFoe && hit.target in reel.foes
            val left = if (onBoss) BOSS_X + BOSS_NUMBER_LEFT else centreOf(hit.target).x
            var top =
                if (onBoss) {
                    BOSS_NUMBER_TOP - time.step * BOSS_NUMBER_RISE
                } else {
                    centreOf(hit.target).y - time.step * 4
                }
            while (damages.any { kotlin.math.abs(it.y - top) < DIGIT_GAP && kotlin.math.abs(it.x - left) < 20 }) {
                top -= DIGIT_GAP
            }
            damages += Damage(left, top.coerceAtLeast(1), total, hit.heal)
        }
    }
    val calls =
        reel.castsAt(time).map { (cast, local) ->
            val from = centreOf(cast.actor)
            val to = cast.hits.firstOrNull()?.let { centreOf(it.target) }
            val caster =
                when {
                    cast.actor in reel.foes -> Caster.Foe
                    cast.actor == reel.party.first() -> Caster.Hero
                    else -> Caster.Pet
                }
            FxCall(cast.fx, local, from, if (cast.fx.supportive || to == null) from else to, caster)
        }
    val gauges =
        reel.party.mapIndexed { i, unit ->
            val home = formation[i]
            val width =
                when {
                    duel -> DUEL_BAR
                    reel.party.size <= 2 -> SPRITE_SIZE - 4
                    else -> SMALL_BAR
                }
            val left = home.x + (SPRITE_SIZE - width) / 2
            val top = if (home.y == BACK_GROUND) home.y - BACK_BAR else FRONT_BAR
            Gauge(left, top, width, now.health[unit], now.energy[unit])
        } +
            reel.foes.indices.filter { !bossFoe && !down(reel.foes[it]) }.map { i ->
                val unit = reel.foes[i]
                val width = if (duel) DUEL_BAR else FOE_BAR
                Gauge(
                    homes[i].x + coming + (SPRITE_SIZE - width) / 2,
                    if (duel && homes[i].y == GROUND) FRONT_BAR else homes[i].y - FOE_BAR_TOP,
                    width,
                    now.health[unit],
                    foe = true,
                )
            }
    val sparks =
        if (outro && reel.won) {
            (0 until 8).map { Dot(20 + it * 18, 40 - (time.at * 2 + it * 7) % 36, Glow.Spark, 1, 3) }
        } else {
            emptyList()
        }
    val states =
        reel.party.indices.flatMap { i ->
            val unit = reel.party[i]
            val pose = poses[i]
            val fall = falls.getValue(unit)
            if (fall.down) {
                dust(pose.x, formation[i].y, SPRITE_SIZE, fall.age)
            } else {
                val light = if (fall.rising) sparkle(pose.x, pose.y, fall.age) else emptyList()
                light + markDots(now.marks.getOrElse(unit) { emptySet() }, pose.x, pose.y, SPRITE_SIZE, time.at)
            }
        } +
            reel.foes.indices.flatMap { i ->
                val unit = reel.foes[i]
                val foe = foes[i]
                val side = if (foe.big) SPRITE_SIZE * 2 else SPRITE_SIZE
                if (foe.down) {
                    dust(foe.x, foe.y, side, falls.getValue(unit).age)
                } else {
                    markDots(now.marks.getOrElse(unit) { emptySet() }, foe.x, foe.y, side, time.at)
                }
            }
    return SceneShot(
        "wide-" + sceneOfReel(picture, reel),
        poses,
        homes = formation.map { Pose(it.x, it.y) },
        scroll = if (time.intro) ((time.at - REEL_INTRO) * WALK_SPEED).mod(SCENE_WIDTH) else 0,
        foes = foes,
        damages = damages,
        dots = states + sparks,
        acting = beat?.actor?.let(reel.party::indexOf)?.takeIf { it >= 0 },
        fx = calls,
        gauges = gauges,
        bossHp = if (bossFoe) now.health[reel.foes.first()] else null,
    )
}
