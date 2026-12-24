package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import dawn.core.SPRITE_SIZE

private const val ICON_FX = 2
private const val LUNGE = 3
private const val SMALL_FOE_TOP = 10
private const val NUMBER_TOP = 1
private const val BOSS_NUMBER_TOP = 18
private const val CHEER = 8
private const val BOSS_BAR_LIFT = -6
private val hop = listOf(0, -2, -4, -2)

/** 전투 한 판을 상태바 장면으로. 원정대장, 둘째 자리의 캐릭터, 적 하나만. */
internal fun reelIcon(
    picture: StatusBarPicture,
    reel: Reel,
    stage: IconStage,
    frame: Int,
): IconShot {
    val time = reel.timeOf(frame)
    val now = reel.vitalsAt(time)
    val beat = reel.beats.getOrNull(time.beat)
    val wide = stage === wideStage
    val leader = reel.party.first()
    val second = reel.party.getOrElse(picture.slot) { leader }
    val breath = time.at / 2 % 2
    val outro = !time.intro && time.beat < 0
    val targets = beat?.hits.orEmpty().map { it.target }
    val foe =
        beat?.actor?.takeIf { it in reel.foes }
            ?: targets.firstOrNull { it in reel.foes }
            ?: reel.foes.firstOrNull { now.health[it] > 0f }
            ?: reel.foes.last()
    val big = reel.boss && reel.foes.size == 1 && wide
    val foeHome = if (big) stage.boss else stage.foe
    val coming = if (time.intro) (REEL_INTRO - time.at) * (stage.width - foeHome) / REEL_INTRO else 0

    fun member(
        unit: Int,
        home: Int,
    ): Pose {
        val monster = isMonster(picture.cast[if (unit == leader) 0 else 1].sprite)
        val fall = reel.fallOf(unit, time)
        return when {
            time.intro -> {
                Pose(home, -((time.at + unit) / 2 % 2), (time.at + unit) / 2 % 2, monster)
            }

            fall.down -> {
                // 보스전의 아래 막대가 주저앉은 몸을 덮지 않게 올림.
                downPose(IntOffset(home, if (reel.boss) BOSS_BAR_LIFT else 0), monster, fall.age, breath)
            }

            fall.rising -> {
                risingPose(IntOffset(home, 0), monster)
            }

            outro && reel.won -> {
                val since = time.at - reel.outroStart
                Pose(home, if (since < CHEER) hop[since % hop.size] else -1, breath, monster)
            }

            else -> {
                val lunge = if (beat?.actor == unit && time.step in 1..2) LUNGE else 0
                val flinch = if (unit in targets && beat?.actor in reel.foes && time.step in 1..2) 2 else 0
                Pose(home + lunge - flinch, 0, (breath + unit) % 2, monster)
            }
        }
    }
    val petHome = if (big) stage.bossPet else stage.pet
    val hero = member(leader, stage.hero)
    // 한 명뿐이면 넓은 그림의 둘째 자리를 비움.
    val pet = if (wide && second == leader) Pose(-SPRITE_SIZE, 0) else member(second, petHome)

    fun centreOfUnit(unit: Int): IntOffset =
        when (unit) {
            leader -> IntOffset((stage.hero + SPRITE_SIZE / 2).coerceAtLeast(2), 18)
            second -> IntOffset((petHome + SPRITE_SIZE / 2).coerceAtLeast(2), 18)
            else -> IntOffset(foeHome + if (big) SPRITE_SIZE / 2 else stage.foeSide / 2, if (big) 18 else 22)
        }
    val shown = setOfNotNull(leader.takeIf { wide }, second, foe)
    val calls =
        reel
            .castsAt(time)
            .filter { (cast, _) -> cast.actor in shown }
            .mapNotNull { (cast, local) ->
                val fx = cast.fx.copy(size = minOf(cast.fx.size, ICON_FX))
                if (local >= fxFrames(fx.size)) return@mapNotNull null
                val from = centreOfUnit(cast.actor)
                val to = cast.hits.firstOrNull { it.target in shown }?.let { centreOfUnit(it.target) }
                val caster =
                    when {
                        cast.actor in reel.foes -> Caster.Foe
                        cast.actor == leader -> Caster.Hero
                        else -> Caster.Pet
                    }
                FxCall(fx, local, from, if (fx.supportive || to == null) from else to, caster)
            }
    val number =
        beat
            ?.takeIf { wide && time.step > 0 }
            ?.hits
            // 작은 그림에서는 아군 얼굴을 가리지 않게 적에게 준 피해만.
            ?.filter { it.target == foe && !it.heal }
            ?.maxByOrNull { it.amount }
            ?.let { hit ->
                // 큰 보스의 숫자는 얼굴 아래에.
                val top = if (big) BOSS_NUMBER_TOP else NUMBER_TOP
                Damage(centreOfUnit(hit.target).x, top + BEAT_FRAMES - time.step, hit.amount, hit.heal)
            }
    val struck = foe in targets && time.step in 1..2
    val fallen = now.health[foe] <= 0f
    val standing =
        Foe(
            reel.sprites[foe],
            foeHome + coming + if (struck) 2 else 0,
            if (big) -breath else SMALL_FOE_TOP + breath,
            breath,
            flash = struck && time.step == 1,
            big = big,
        )
    // 좁은 그림에는 둘째 자리만 보이고, 한 명뿐인 원정대는 넓은 그림에서 원정대장만.
    val marked =
        listOfNotNull(
            (leader to hero).takeIf { wide },
            (second to pet).takeIf { !wide || second != leader },
        ).filterNot { it.second.down }
            .flatMap { (unit, pose) ->
                markDots(now.marks.getOrElse(unit) { emptySet() }, pose.x, pose.y, SPRITE_SIZE, time.at)
            }
    val foeSide = if (big) SPRITE_SIZE else stage.foeSide
    val foeMarks =
        if (fallen) {
            emptyList()
        } else {
            markDots(now.marks.getOrElse(foe) { emptySet() }, standing.x, standing.y, foeSide, time.at)
        }
    return IconShot(
        scroll = if (time.intro) ((time.at - REEL_INTRO) * 2).mod(wideStage.width) else 0,
        hero = hero,
        pet = pet,
        foe = if (fallen) standing.sunk(reel.fallOf(foe, time).age) else standing,
        dots = marked + foeMarks,
        fx = calls,
        damages = listOfNotNull(number),
        bossHp = if (reel.boss) now.health[foe] else null,
    )
}
