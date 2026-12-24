package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import dawn.core.SPRITE_SIZE
import dawn.core.statusbar.Activity
import dawn.core.statusbar.secondSlotOf
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitWindow

/** 움직임을 멈췄을 때 보이는 프레임. 사냥에서 공격이 닿는 순간. */
internal const val ICON_STILL_FRAME = 10

/** 애니메이션 프레임 번호의 주기. 모든 동작의 주기와 배경 흐름이 함께 끊김 없이 이어지는 값. */
const val FRAME_CYCLE = 6528

private const val FIGHT_MILLIS = 125L
private const val WALK_MILLIS = 200L
private const val CAMP_MILLIS = 250L
private const val REST_MILLIS = 500L
private const val BREATH_MILLIS = 500L
private const val BED_HERO = 1
private const val BED_PET = 34
private const val BED_BLANKET = 20

/** 전투 기록을 보일 때 둘째 자리가 바뀌는 프레임 수. */
private const val REEL_TURN = BEAT_FRAMES * 8

/** 상태바 그림의 자리. 넓은 그림은 68칸, 정사각 그림은 32칸. */
internal class IconStage(
    val width: Int,
    val hero: Int,
    val pet: Int,
    val bossPet: Int,
    val foe: Int,
    val boss: Int,
    val foeSide: Int = SPRITE_SIZE / 2,
)

internal val wideStage =
    IconStage(width = 68, hero = 0, pet = 24, bossPet = 17, foe = 47, boss = 36, foeSide = 22)
internal val squareStage =
    IconStage(width = 32, hero = -32, pet = -5, bossPet = -7, foe = 17, boss = 16)

/** 상태바 그림 한 프레임. `foe`의 `big`은 원래 크기, 아니면 절반 크기. */
internal data class IconShot(
    val scroll: Int,
    val hero: Pose,
    val pet: Pose,
    val foe: Foe? = null,
    val back: List<Dot> = emptyList(),
    val dots: List<Dot> = emptyList(),
    val fx: List<FxCall> = emptyList(),
    val frontDrop: Int = 0,
    val damages: List<Damage> = emptyList(),
    val bossHp: Float? = null,
)

/** 지금 활동에 맞는 프레임 간격. 숨 쉬는 것만 움직이면 가장 느림. */
internal fun frameMillisOf(
    activity: Activity,
    worn: Boolean,
): Long =
    if (worn) {
        REST_MILLIS
    } else {
        when (activity) {
            Activity.BossFight, Activity.Growth, Activity.Onslaught, Activity.Hunting -> FIGHT_MILLIS
            Activity.Patrol -> WALK_MILLIS
            Activity.Upkeep -> CAMP_MILLIS
            Activity.Resting, Activity.Retired -> REST_MILLIS
        }
    }

/** 상태바의 둘째 자리가 바뀌지 않는 한 판의 프레임 수. 전투에서는 기술이 끊기지 않는 판의 길이. */
internal fun waveFramesOf(activity: Activity): Int =
    when (activity) {
        Activity.Hunting -> HUNT
        Activity.Onslaught -> ASSAULT
        Activity.BossFight, Activity.Patrol -> DUEL
        else -> CALM
    }

/** 셋 이상이면 이번 판의 둘째 캐릭터를 환수 자리에 세운 그림. */
internal fun slotted(picture: StatusBarPicture): StatusBarPicture {
    if (picture.others.isEmpty()) return picture
    val cast = picture.cast
    val frames = if (replayed(picture) != null) REEL_TURN else waveFramesOf(picture.activity)
    val wave = picture.frame.mod(FRAME_CYCLE) / frames
    val slot = secondSlotOf(cast.map { it.look.level }, wave) ?: return picture
    val second = cast[slot]
    return picture.copy(second = second, pet = second.look, others = emptyList(), slot = slot)
}

/** [full]의 프레임에 해당하는 상태바 장면. 좁은 그림은 환수만 보임. */
internal fun iconShotOf(
    full: StatusBarPicture,
    stage: IconStage,
): IconShot {
    val picture = if (stage === squareStage) full else slotted(full)
    val frame = picture.frame
    if (picture.activity == Activity.Retired) return retiredIcon(picture, stage, frame)
    replayed(picture)?.let { return reelIcon(picture, it, stage, frame) }
    val heroDown = picture.hero.level == HealthLevel.Down
    val petDown = picture.pet.level == HealthLevel.Down
    val worn = petDown && (heroDown || stage === squareStage)
    val calm = IconShot(0, Pose(stage.hero, 0), Pose(stage.pet, 0, flip = false))
    val shot =
        when (picture.activity) {
            Activity.Hunting -> {
                if (worn) calm else skirmish(picture, stage, frame, period = HUNT, walk = 8, speed = 2)
            }

            Activity.Onslaught -> {
                if (worn) {
                    calm
                } else {
                    skirmish(
                        picture,
                        stage,
                        frame,
                        period = ASSAULT,
                        walk = 4,
                        speed = 3,
                    )
                }
            }

            Activity.BossFight -> {
                if (worn) calm else duel(picture, stage, frame)
            }

            Activity.Patrol -> {
                if (worn) calm else march(stage, frame)
            }

            Activity.Upkeep -> {
                campfire(stage, frame)
            }

            Activity.Resting -> {
                asleep(stage, frame)
            }

            Activity.Growth -> {
                ascend(stage, frame)
            }

            Activity.Retired -> {
                calm
            }
        }
    val beat = (BREATH_MILLIS / frameMillisOf(picture.activity, worn)).toInt().coerceAtLeast(1)

    fun slumped(
        x: Int,
        member: Int,
    ) = downPose(IntOffset(x, 0), isMonster(picture.cast[member].sprite), SETTLED, frame / beat % 2)
    val hero = if (heroDown) slumped(stage.hero, 0) else shot.hero
    val pet = if (petDown) slumped(shot.pet.x, 1) else shot.pet
    val sweat =
        listOf(heroDown to stage.hero.coerceAtLeast(0) + 18, petDown to pet.x + 22)
            .filter { (down, x) -> down && x > 0 }
            .flatMap { (_, x) -> drop(x, 8 + frame % 4) }
    val facing = picture.activity in facingFoe && isMonster(picture.cast[1].sprite)
    return shot.copy(hero = hero, pet = pet.copy(flip = pet.flip || facing), dots = shot.dots + sweat)
}

/** 적이 오른쪽에 있거나 오른쪽으로 걸어 왼쪽을 보는 환수와 마물 그림을 뒤집는 활동. */
private val facingFoe = setOf(Activity.Patrol, Activity.Hunting, Activity.Onslaught, Activity.BossFight)

private fun drop(
    x: Int,
    y: Int,
) = listOf(Dot(x - 1, y + 1, Glow.SweatEdge, 4, 4), Dot(x, y, Glow.Sweat, 1, 2), Dot(x - 1, y + 2, Glow.Sweat, 3, 2))

private fun stepping(
    x: Int,
    frame: Int,
    flip: Boolean = false,
): Pose {
    val step = frame / 2 % 2
    return Pose(x, -step, if (frame % 4 < 2) 0 else 1, flip)
}

private fun idle(
    x: Int,
    frame: Int,
) = Pose(x, 0, frame / 4 % 2)

private fun march(
    stage: IconStage,
    frame: Int,
) = IconShot(
    scroll = frame % stage.width.coerceAtLeast(wideStage.width),
    hero = stepping(stage.hero, frame),
    pet = stepping(stage.pet, frame + 2),
    dots =
        listOf(stage.hero + 7, stage.pet + 7)
            .filter { it > 2 && frame % 4 < 2 }
            .flatMap { listOf(Dot(it - frame % 4, 29, Glow.Sleep, 2), Dot(it - 3 - frame % 4, 28, Glow.Sleep)) },
)

private fun centreOf(x: Int) = IntOffset((x + SPRITE_SIZE / 2).coerceAtLeast(2), 18)

private fun smallCentre(
    x: Int,
    side: Int,
) = IntOffset(x + side / 2, 22)

private val popFx = SkillFx(FxShape.Burst, FxTone.Gold, size = 2, count = 4, detail = FxDetail.Stars)

private fun foeKey(
    picture: StatusBarPicture,
    index: Int,
): String {
    val keys = beastsOf(regionOf(picture.stage))
    return keys[(picture.stage + index).mod(keys.size)]
}

/** 걷다가 오른쪽에서 온 작은 적을 원정대장과 환수가 차례로 치고 터뜨림. */
private fun skirmish(
    picture: StatusBarPicture,
    stage: IconStage,
    frame: Int,
    period: Int,
    walk: Int,
    speed: Int,
): IconShot {
    val wave = frame / period
    val time = frame % period
    val marching = time < walk
    val dead = time >= period - 4
    val cast = picture.cast
    val foeAt = if (marching) stage.width + (stage.foe - stage.width) * (time + 1) / walk else stage.foe
    val target = smallCentre(stage.foe, stage.foeSide)
    val calls =
        listOfNotNull(
            call(cast[0], Caster.Hero, time - walk, wave % 2 == 1, stage.hero, target),
            call(cast[1], Caster.Pet, time - walk - 4, wave % 4 == 2, stage.pet, target),
            FxCall(popFx, time - (period - 4) + 4, target, target, Caster.Foe).takeIf { dead },
        ).filter { stage !== squareStage || it.caster != Caster.Hero }

    fun acting(at: Int) = time - at in 0..1
    val hero = if (marching) stepping(stage.hero, frame) else idle(stage.hero + if (acting(walk)) 3 else 0, frame)
    val pet = if (marching) stepping(stage.pet, frame + 2) else idle(stage.pet + if (acting(walk + 4)) 3 else 0, frame)
    val hit = calls.any { it.hits() }
    val foe =
        Foe(foeKey(picture, wave), foeAt + if (hit) 2 else 0, 32 - stage.foeSide, frame / 2 % 2, flash = hit)
            .takeUnless { dead }
    return IconShot((wave * walk + minOf(time, walk)) * speed % wideStage.width, hero, pet, foe, fx = calls)
}

/** 적에게 닿는 순간인지 여부. */
private fun FxCall.hits() = caster != Caster.Foe && !fx.supportive && frame == fxFrames(fx.size) / 2

private fun call(
    actor: PartyActor,
    caster: Caster,
    local: Int,
    skilled: Boolean,
    home: Int,
    target: IntOffset,
): FxCall? {
    val set = skillsOf(actor.sprite)
    val chosen = if (skilled) set.skill else set.basic
    // 작은 그림의 효과는 2까지. 판 안에서 끝나야 다음 캐릭터로 바뀜.
    val fx = chosen.copy(size = minOf(chosen.size, ICON_FX))
    if (actor.look.level == HealthLevel.Down || local !in 0 until fxFrames(fx.size)) return null
    val from = centreOf(home)
    return FxCall(fx, local, from, if (fx.supportive) from else target, caster)
}

private const val HUNT = 24
private const val ASSAULT = 16
private const val DUEL = 48
private const val CALM = 24
private const val ICON_FX = 2

/** 큰 보스와 주고받는 공격. 예고 뒤에 필살기. */
private fun duel(
    picture: StatusBarPicture,
    stage: IconStage,
    frame: Int,
): IconShot {
    val time = frame % DUEL
    val cast = picture.cast
    val boss = bossSkillsOf(bossSpriteOf(picture.stage))
    val wide = stage === wideStage
    val bossCentre = if (wide) centreOf(stage.boss) else smallCentre(stage.boss, stage.foeSide)
    val party = centreOf(if (wide) stage.bossPet else stage.pet)
    val skilled = frame / DUEL % 2 == 1

    fun foeCall(
        fx: SkillFx,
        at: Int,
    ) = FxCall(fx, time - at, bossCentre, party, Caster.Foe).takeIf { time - at in 0 until fxFrames(fx.size) }
    val calls =
        listOfNotNull(
            call(cast[0], Caster.Hero, time, skilled, stage.hero, bossCentre).takeIf { wide },
            call(cast[1], Caster.Pet, time - 8, false, party.x - SPRITE_SIZE / 2, bossCentre),
            foeCall(boss.basic, 16),
            call(cast[0], Caster.Hero, time - 20, false, stage.hero, bossCentre).takeIf { wide },
            foeCall(bossWarning, 24),
            foeCall(boss.skill, 32),
        )
    val struck = calls.any { it.caster == Caster.Foe && it.fx != bossWarning && it.frame - it.fx.size * 2 in 0..1 }
    val hurt = calls.any { it.hits() }
    val back = if (struck) -2 else 0

    fun lunge(at: Int) = if (time - at in 0..1) 2 else 0
    return IconShot(
        scroll = 0,
        hero = idle((stage.hero + back).coerceAtLeast(stage.hero.coerceAtMost(0)) + lunge(0) + lunge(20), frame),
        pet = idle((if (wide) stage.bossPet else stage.pet) + back + lunge(8), frame),
        foe =
            Foe(
                bossSpriteOf(picture.stage),
                stage.boss + if (hurt) 2 else 0,
                if (wide) -frame / 3 % 2 else 14,
                frame / 3 % 2,
                hurt,
            ).copy(big = wide),
        fx = calls,
    )
}

/** 모닥불이 흔들리고 원정대는 숨 쉬며 환수는 두리번거림. */
private fun campfire(
    stage: IconStage,
    frame: Int,
): IconShot {
    val wide = stage === wideStage
    val left = if (wide) 30 else 22
    val fire =
        flames[frame % flames.size].flatMapIndexed { i, height ->
            val x = left + i * 3
            listOf(
                Dot(x, 31 - height, Glow.Flame, 3, height),
                Dot(x + 1, 31 - height / 2, Glow.FlameCore, 1, height / 2),
            )
        }
    val sparks =
        (0 until 3).map {
            Dot(
                left + 1 + it * 3 + (frame + it) % 2,
                17 - (frame * 3 + it * 5) % 16,
                Glow.Ember,
            )
        }
    val breath = if (frame / 4 % 2 == 0) 1f else 0.93f
    return IconShot(
        scroll = 0,
        hero = Pose(stage.hero, 0, if (frame % 24 < 2) EYES_CLOSED_FRAME else 0, squash = breath),
        pet =
            Pose(
                stage.pet + if (wide) 6 else -3,
                0,
                frame / 4 % 2,
                flip = frame / 8 % 2 == 1,
                squash = 1.93f - breath,
            ),
        dots = fire + sparks,
    )
}

private val stars = listOf(3 to 3, 14 to 8, 26 to 2, 33 to 11, 47 to 5, 61 to 9, 65 to 2)

/** 잠든 숨, 반짝이는 별과 달, 깜박이는 창. */
private fun asleep(
    stage: IconStage,
    frame: Int,
): IconShot {
    val twinkle =
        stars.mapIndexedNotNull { i, (x, y) ->
            when ((frame + i) % 4) {
                0 -> listOf(Dot(x - 1, y, Glow.Light, 3, 1), Dot(x, y - 1, Glow.Light, 1, 3))
                1, 2 -> listOf(Dot(x, y, Glow.Light))
                else -> null
            }
        }
    val windows = listOf(Dot(31, 23, Glow.Ember, 2, 2), Dot(62, 22, Glow.Ember, 2, 2))
    val z =
        listOf(stage.hero + 20, stage.pet + 22)
            .filter { it in 0 until stage.width - 4 }
            .flatMapIndexed { i, x ->
                val rise = (frame + i * 2) % 4 * 3
                listOf(
                    Dot(x + rise / 3, 12 - rise, Glow.Sleep, 4),
                    Dot(x + rise / 3 + 2, 13 - rise, Glow.Sleep),
                    Dot(x + rise / 3, 14 - rise, Glow.Sleep, 4),
                )
            }
    val breath = if (frame % 2 == 0) 1f else 0.92f
    return IconShot(
        scroll = 0,
        hero = Pose(stage.hero, 0, EYES_CLOSED_FRAME, squash = breath),
        pet = Pose(stage.pet, 0, EYES_CLOSED_FRAME, squash = 1.92f - breath),
        back = twinkle.flatten() + windows.filterIndexed { i, _ -> frame / 4 % 2 != i },
        dots = z,
    )
}

private val hops = listOf(0, -2, -4, -5, -4, -2, 0, 0)

/** 빛기둥이 솟고 원정대가 뛰어오름. */
private fun ascend(
    stage: IconStage,
    frame: Int,
): IconShot {
    val homes = listOf(stage.hero + 16, stage.pet + 16).filter { it in 0 until stage.width }
    val pillars =
        homes.flatMapIndexed { i, x ->
            val width = 6 + (frame + i * 2) % 4 * 3
            listOf(Dot(x - width / 2, 0, Glow.Light, width, 32), Dot(x - 1 - frame % 2, 0, Glow.Spark, 3, 32))
        }
    val sparkles =
        (0 until 8).map { i ->
            val y = 30 - (frame * 2 + i * 9) % 32
            val x = (i * 23 + frame / 8 % 4 * 5) % (stage.width - 3) + 1
            listOf(Dot(x - 1, y, Glow.Spark, 3, 1), Dot(x, y - 1, Glow.Spark, 1, 3))
        }
    return IconShot(
        scroll = 0,
        hero = Pose(stage.hero, hops[frame % hops.size], frame / 2 % 2),
        pet = Pose(stage.pet, hops[(frame + 4) % hops.size], frame / 2 % 2),
        back = pillars,
        dots = sparkles.flatten(),
    )
}

/** 요양소의 이불이 숨 쉬듯 오르내리거나, 온천의 김과 물결이 일렁임. */
private fun retiredIcon(
    picture: StatusBarPicture,
    stage: IconStage,
    frame: Int,
): IconShot {
    val spring = picture.rest == LimitWindow.Weekly
    val breath = frame % 2
    val dots =
        if (spring) {
            val steam =
                (0 until 6).map { i ->
                    val rise = (frame * 2 + i * 5) % 16
                    Dot((i * 13 + 4) % stage.width + (rise / 3) % 2, 22 - rise, Glow.Steam, 2, 2)
                }
            val ripple =
                (0 until stage.width step 12).map {
                    Dot(
                        it + frame % 6 * 2,
                        25 + (it / 12 % 2) * 3,
                        Glow.Steam,
                        4,
                    )
                }
            steam + ripple
        } else {
            val sway = frame % 4
            listOf(
                Dot(stage.width / 2 - 8 + sway, 4, Glow.Light, 2, 6),
                Dot(stage.width / 2 + 6 - sway, 6, Glow.Light, 1, 5),
                Dot(3 + sway * 2, 3 + sway, Glow.Spark),
            )
        }
    val wide = stage === wideStage

    fun bed(
        member: Int,
        offset: Int,
    ) = bedTop(picture.cast[member].sprite, BED_BLANKET, 1 + offset)
    return IconShot(
        scroll = 0,
        hero =
            Pose(
                if (wide) BED_HERO else stage.hero,
                bed(0, if (spring) breath else 0),
                EYES_CLOSED_FRAME,
                squash =
                    1f - breath * 0.05f,
            ),
        pet =
            Pose(
                if (wide) BED_PET else stage.pet,
                bed(1, if (spring) 1 - breath else 0),
                EYES_CLOSED_FRAME,
                squash =
                    0.95f + breath * 0.05f,
            ),
        dots = dots,
        frontDrop = breath,
    )
}
