package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import dawn.core.SPRITE_SIZE
import dawn.core.statusbar.Activity
import dawn.core.statusbar.sceneOf
import dawn.core.statusbar.touringStage
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitWindow
import dawn.desktop.AppState
import dawn.desktop.text.text
import dawn.desktop.ui.SCENE_WIDTH
import kotlin.math.abs

internal const val FOE_HOME = 96
private const val SECOND_FOE_HOME = 132
private const val THIRD_FOE_HOME = 116
private const val CROWD = 5
private const val BOSS_HOME = 98
private const val BOSS_TOP = 2
private const val STRIKE_GAP = 24
private const val REGION_STAGES = 20
private const val MID_STAGE = 10
private const val LANDS = 6
private const val EYES_CLOSED = 3
private const val BLANKET = 54
private const val FIRE_X = 82
private const val STROLL_PAUSE = 12
private const val SWEAT_TOP = 36
private const val SWEAT_FALL = 6
private const val SWEAT_LEFT = 7

/** 장면에 점으로 그리는 효과의 색 역할. */
internal enum class Glow {
    Flame,
    FlameCore,
    Ember,
    Spark,
    Light,
    Steam,
    Sleep,
    Sweat,
    SweatEdge,
    Shield,
    Poison,
    Blood,
}

internal data class Dot(
    val x: Int,
    val y: Int,
    val glow: Glow,
    val width: Int = 1,
    val height: Int = 1,
)

/** 캐릭터 하나의 자리와 동작. `x`, `y`는 그림의 왼쪽 위, `frame`은 동작 그림의 칸, `turn`은 눕는 각도. */
internal data class Pose(
    val x: Int,
    val y: Int = GROUND,
    val frame: Int = 0,
    val flip: Boolean = false,
    val squash: Float = 1f,
    val turn: Float = 0f,
    val down: Boolean = false,
)

/** 적 하나. `sprite`는 마물이나 보스의 그림 이름, `big`은 두 배 크기. */
internal data class Foe(
    val sprite: String,
    val x: Int,
    val y: Int = GROUND,
    val frame: Int = 0,
    val flash: Boolean = false,
    val turn: Float = 0f,
    val big: Boolean = false,
    val squash: Float = 1f,
    val down: Boolean = false,
)

internal data class Damage(
    val x: Int,
    val y: Int,
    val amount: Long,
    val heal: Boolean = false,
)

/**
 * 한 프레임에 그릴 것. 배경과 앞 그림은 `assets/scenes`의 파일 이름.
 *
 * `party`는 0번이 원정대장, 1번이 환수인 캐릭터들이고 `homes`는 막대와 기술이 나가는 제자리.
 */
internal data class SceneShot(
    val backdrop: String,
    val party: List<Pose>,
    val homes: List<Pose> = party,
    val front: String? = null,
    val scroll: Int = 0,
    val foes: List<Foe> = emptyList(),
    val damages: List<Damage> = emptyList(),
    val unseen: Int = 0,
    val dots: List<Dot> = emptyList(),
    val fx: List<FxCall> = emptyList(),
    /** 전투 기록을 보일 때의 체력과 신성력 막대. 비어 있으면 기력 막대를 그림. */
    val gauges: List<Gauge> = emptyList(),
    val bossHp: Float? = null,
    /** 지금 동작을 하는 캐릭터의 번호. */
    val acting: Int? = null,
) {
    val hero: Pose get() = party[0]
    val pet: Pose get() = party[1]
    val heroBar: Int get() = homes[0].x
    val petBar: Int get() = homes[1].x
}

/** 전투 한 판의 흐름. 다가오기, 번갈아 치기, 쓰러지기의 프레임 수. */
internal class Encounter(
    val approach: Int,
    val strike: Int,
    val strikes: Int,
    val fall: Int,
    val speed: Int,
    val foes: Int = 1,
    val boss: Boolean = false,
) {
    val period = approach + strike * strikes + fall
}

private val hunting = Encounter(approach = 8, strike = 4, strikes = 3, fall = 4, speed = 2)
private val onslaught = Encounter(approach = 6, strike = 3, strikes = 4, fall = 4, speed = 3, foes = 2)
private val bossFight = Encounter(approach = 0, strike = 5, strikes = 2, fall = 0, speed = 0, boss = true)

private val campSeats =
    listOf(
        IntOffset(10, GROUND),
        IntOffset(122, GROUND),
        IntOffset(24, BACK_GROUND),
        IntOffset(50, BACK_GROUND),
        IntOffset(104, BACK_GROUND),
        IntOffset(132, BACK_GROUND),
    )
private val villageSeats = listOf(4, 30, 56, 82, 108, 132).map { IntOffset(it, BACK_GROUND) }
private val hop = listOf(0, -3, -6, -7, -6, -3, 0, 0)
internal val flames = listOf(listOf(5, 9, 6), listOf(7, 11, 4), listOf(4, 8, 8), listOf(6, 12, 5))

internal fun regionOf(stage: Int) = (stage.coerceAtLeast(1) - 1) % (LANDS * REGION_STAGES) / REGION_STAGES

/** [stage]의 보스 그림 이름. 땅의 열째 스테이지까지는 중간 보스, 그 뒤는 땅 보스. */
internal fun bossSpriteOf(stage: Int): String = bossArtOf(regionOf(stage), isMid(stage))

internal fun isMid(stage: Int) = (stage.coerceAtLeast(1) - 1) % REGION_STAGES < MID_STAGE

/** 마지막으로 계산한 프레임의 모습을 들고 있음. */
internal class LastShot(
    private val picture: StatusBarPicture,
    private val hour: Int,
) {
    private var frame = -1
    private var shot: SceneShot? = null

    fun at(next: Int): SceneShot =
        shot?.takeIf { next == frame } ?: shotOf(picture, next, hour).also {
            frame = next
            shot = it
        }
}

/** 다시 보여 주는 전투의 장소와 상대. 전투를 보여 주지 않으면 없음. */
internal fun battleCaption(
    state: AppState,
    now: Long,
): String? {
    val picture = pictureOf(state, 0, dark = false, stage = touringStage(now), now = now)
    return replayed(picture)?.let { reelCaption(state.settings.text, it, picture.activity) }
}

/** 장면을 설명하는 장소와 활동. */
internal fun sceneCaption(
    state: AppState,
    now: Long,
): String {
    battleCaption(state, now)?.let { return it }
    val picture = pictureOf(state, 0, dark = false, stage = touringStage(now), now = now)
    val scene = sceneOf(picture.activity, picture.stage, picture.rest)
    val region = regionOf(picture.stage)
    val text = state.settings.text
    val place =
        when {
            picture.activity == Activity.Resting -> text.village
            scene == "camp" -> text.camp
            scene == "growth" -> text.altar
            scene == "rest-ward" -> text.ward
            scene == "rest-spring" -> text.spring
            scene.endsWith("-boss") -> text.bossRoom(region)
            scene.endsWith("-mid") -> text.midway(region)
            scene.endsWith("-deep") -> text.deepIn(region)
            else -> text.regionPath(region)
        }
    val doing =
        if (worn(picture)) {
            text.sceneWorn
        } else {
            text.sceneDoing(picture.activity, text.bossName(region, isMid(picture.stage)))
        }
    return text.scene(place, doing)
}

/** [frame]번째 프레임의 장면. [hour]는 마을의 낮, 저녁, 밤을 정하는 지역 시각. */
internal fun shotOf(
    picture: StatusBarPicture,
    frame: Int,
    hour: Int,
): SceneShot {
    replayed(picture)?.let { return reelShot(picture, it, frame) }
    val acted =
        when (picture.activity) {
            Activity.Patrol -> patrol(picture, frame)
            Activity.Hunting -> fought(picture, battle(picture, frame, hunting), frame, hunting)
            Activity.Onslaught -> fought(picture, battle(picture, frame, onslaught), frame, onslaught)
            Activity.BossFight -> fought(picture, battle(picture, frame, bossFight), frame, bossFight)
            Activity.Upkeep -> camp(picture, frame)
            Activity.Resting -> village(picture, frame, hour)
            Activity.Retired -> retired(picture, frame)
            Activity.Growth -> growth(picture, frame)
        }
    if (picture.activity == Activity.Retired) return acted
    val formation = formationOf(picture.cast.size)
    val shot =
        if (worn(picture) && picture.activity in marching) {
            SceneShot(backdrop(picture), formation.map { Pose(it.x, it.y) })
        } else {
            acted
        }
    val levels = picture.cast.map { it.look.level }
    val down = levels.indices.filter { levels[it] == HealthLevel.Down }

    fun slumped(i: Int) = downPose(formation[i], isMonster(picture.cast[i].sprite), SETTLED)
    return shot.copy(
        party = shot.party.mapIndexed { i, pose -> if (i in down) slumped(i) else pose },
        homes = shot.homes.mapIndexed { i, pose -> if (i in down) slumped(i) else pose },
        dots = shot.dots + down.flatMap { sweat(formation[it], frame) },
    )
}

/** 지금 활동에서 보일 전투 기록. 쉬거나 쓰러진 때에는 없음. */
internal fun replayed(picture: StatusBarPicture): Reel? =
    picture.reel?.takeIf { picture.activity in marching && !worn(picture) }

/** 흐름이나 적이 있는 활동. */
private val marching = setOf(Activity.Patrol, Activity.Hunting, Activity.Onslaught, Activity.BossFight)

/** 리타이어가 아닌데 모두의 기력이 다한 상태. */
private fun worn(picture: StatusBarPicture) =
    picture.activity != Activity.Retired && picture.cast.all { it.look.level == HealthLevel.Down }

/** 지친 캐릭터의 머리 옆에서 천천히 흘러내리는 땀방울. 테두리를 먼저 그림. */
private fun sweat(
    home: IntOffset,
    frame: Int,
): List<Dot> {
    val x = home.x + SWEAT_LEFT
    val y = SWEAT_TOP - GROUND + home.y + frame / 2 % SWEAT_FALL
    return listOf(
        Dot(x, y - 1, Glow.SweatEdge, 3, 3),
        Dot(x - 1, y + 1, Glow.SweatEdge, 5, 5),
        Dot(x + 1, y, Glow.Sweat, 1, 2),
        Dot(x, y + 2, Glow.Sweat, 3, 3),
    )
}

private fun backdrop(picture: StatusBarPicture) = "wide-" + sceneOf(picture.activity, picture.stage, picture.rest)

/** 걷는 동작. 환수와 마물 그림은 왼쪽을 보므로 오른쪽으로 갈 때 뒤집음. */
private fun walking(
    x: Int,
    frame: Int,
    flip: Boolean,
    ground: Int = GROUND,
): Pose {
    val step = frame / 2 % 2
    return Pose(x, ground - step, step, flip)
}

private fun standing(
    x: Int,
    frame: Int,
    flip: Boolean,
    ground: Int = GROUND,
) = Pose(x, ground, frame = frame / 6 % 2, flip = flip)

private fun patrol(
    picture: StatusBarPicture,
    frame: Int,
): SceneShot {
    val cast = picture.cast
    val formation = formationOf(cast.size)
    return SceneShot(
        backdrop(picture),
        formation.mapIndexed { i, home -> walking(home.x, frame + i * 2, isMonster(cast[i].sprite), home.y) },
        homes = formation.map { Pose(it.x, it.y) },
        scroll = frame % SCENE_WIDTH,
    )
}

private fun battle(
    picture: StatusBarPicture,
    frame: Int,
    fight: Encounter,
): SceneShot {
    val wave = frame / fight.period
    val time = frame % fight.period
    val striking = time - fight.approach
    val strike = if (striking in 0 until fight.strike * fight.strikes) striking / fight.strike else null
    val phase = striking.mod(fight.strike)
    val cast = picture.cast
    val attacker = strike?.let { strikerOf(cast.map { a -> a.look.level }, fight.strikes, wave, it) }
    val hit = attacker != null && phase >= 1 && phase < fight.strike - 1
    val foes = foesOf(picture.stage, fight, wave, time, frame, cast.size)
    val struck = foes.filter { it.turn == 0f }.minByOrNull { it.x }
    val reach = struck?.let { it.x - STRIKE_GAP } ?: HERO_HOME
    val near =
        when {
            attacker == null -> 0f
            phase == 0 -> 0.6f
            phase < fight.strike - 1 -> 1f
            else -> 0.4f
        }
    val marching = time < fight.approach
    val formation = formationOf(cast.size)
    val party =
        formation.mapIndexed { i, home ->
            val monster = isMonster(cast[i].sprite)
            val own = if (i == attacker) near else 0f
            if (marching) {
                walking(home.x, frame + i * 2, monster, home.y)
            } else {
                val leap = if (monster) (own * (1.6f - own) * 24).toInt() else 0
                standing(towards(home.x, reach, own), frame + i * 6, monster, home.y - leap)
            }
        }
    val walked = wave * fight.approach + minOf(time, fight.approach)
    return SceneShot(
        backdrop(picture),
        party,
        homes = formation.mapIndexed { i, home -> Pose(home.x, home.y, party[i].frame, party[i].flip) },
        scroll = walked * fight.speed % SCENE_WIDTH,
        foes =
            foes.map {
                if (hit && it == struck) it.copy(x = it.x + 4, flash = phase == 1) else it
            },
        damages =
            listOfNotNull(
                struck?.takeIf { hit }?.let {
                    val amount = 11 + (wave * 17 + checkNotNull(strike) * 7) % 29
                    Damage(it.x + SPRITE_SIZE / 2, (if (it.big) 20 else 34) - phase * 4, amount.toLong())
                },
            ),
    )
}

private fun towards(
    from: Int,
    to: Int,
    ratio: Float,
) = from + ((to - from) * ratio).toInt()

/** [wave]번째 판에 [index]번째로 나오는 적의 그림 이름. */
internal fun foeSpriteOf(
    stage: Int,
    fight: Encounter,
    wave: Int,
    index: Int,
): String {
    val keys = beastsOf(regionOf(stage))
    return keys[(stage + wave * fight.foes + index).mod(keys.size)]
}

/** 이번 판의 적. 지역과 판 번호로 정하고, 쓰러진 적은 빠짐. */
private fun foesOf(
    stage: Int,
    fight: Encounter,
    wave: Int,
    time: Int,
    frame: Int,
    crowd: Int,
): List<Foe> {
    fun sprite(index: Int) = foeSpriteOf(stage, fight, wave, index)
    val breath = frame / 4 % 2
    if (fight.boss) {
        return listOf(Foe(bossSpriteOf(stage), BOSS_HOME, BOSS_TOP + breath, big = true))
    }
    val marching = time < fight.approach

    fun arrive(home: Int) = if (marching) towards(SCENE_WIDTH, home, time.toFloat() / fight.approach) else home
    val fallStart = fight.period - fight.fall
    if (fight.foes == 1) {
        val foe = Foe(sprite(0), arrive(FOE_HOME), frame = breath)
        return listOf(if (time < fallStart) foe else falling(foe, time - fallStart, fight.fall))
    }
    val second = fight.approach + fight.strike * fight.strikes / 2
    val front = Foe(sprite(0), arrive(FOE_HOME), frame = breath)
    val next = sprite(1)
    // 원정대가 다섯부터면 뒷줄에 적 하나가 더 옴.
    val third =
        Foe(sprite(2), arrive(THIRD_FOE_HOME), BACK_GROUND, frame = breath)
            .takeIf { crowd >= CROWD }
            ?.let { if (time < fallStart) it else falling(it, time - fallStart, fight.fall) }
    if (time < second) return listOfNotNull(third, front, Foe(next, arrive(SECOND_FOE_HOME), frame = 1 - breath))
    val stepped = minOf(time - second + 1, fight.fall)
    val back = Foe(next, towards(SECOND_FOE_HOME, FOE_HOME, stepped.toFloat() / fight.fall), frame = 1 - breath)
    return listOfNotNull(
        third,
        back.let { if (time < fallStart) it else falling(it, time - fallStart, fight.fall) },
        falling(front, time - second, fight.fall).takeIf { time - second < fight.fall },
    )
}

private fun falling(
    foe: Foe,
    step: Int,
    steps: Int,
) = foe.copy(y = foe.y + step * 2, frame = EYES_CLOSED, turn = 90f * (step + 1) / steps)

/** 모닥불 양옆에 앉은 원정대. */
private fun camp(
    picture: StatusBarPicture,
    frame: Int,
): SceneShot {
    val breath = if (frame / 6 % 2 == 0) 0.9f else 0.86f
    val blink = if (frame % 40 < 2) EYES_CLOSED else 0
    val fire =
        flames[frame / 2 % flames.size].flatMapIndexed { i, height ->
            val x = FIRE_X - 5 + i * 3
            listOf(
                Dot(x, 61 - height, Glow.Flame, 4, height),
                Dot(x + 1, 61 - height / 2, Glow.FlameCore, 2, height / 2),
            )
        }
    val sparks =
        (0 until 5).map { i ->
            val rise = (frame * 2 + i * 7) % 30
            Dot(FIRE_X - 4 + i * 2 + (rise / 5 + i) % 3, 50 - rise, Glow.Ember)
        }
    val rest =
        picture.others(campSeats) { seat -> Pose(seat.x, seat.y, blink, squash = breath) }
    return SceneShot(
        backdrop(picture),
        listOf(Pose(44, frame = blink, squash = breath), Pose(90, frame = blink, squash = 1.76f - breath)) + rest,
        dots = fire + sparks,
    )
}

/** 두 지점을 오가며 끝에서 잠깐 서는 걸음. */
private fun stroll(
    frame: Int,
    from: Int,
    to: Int,
    pet: Boolean,
): Pose {
    val length = to - from
    val time = frame % (2 * (length + STROLL_PAUSE))
    val back = time >= length + STROLL_PAUSE
    val walked = if (back) time - length - STROLL_PAUSE else time
    val x = if (back) to - minOf(walked, length) else from + minOf(walked, length)
    val flip = if (pet) !back else back
    return if (walked < length) walking(x, frame, flip) else standing(x, frame, flip)
}

/** 원정대장과 환수 말고 다른 캐릭터를 [seats]의 자리에 차례로 앉힘. */
private fun StatusBarPicture.others(
    seats: List<IntOffset>,
    pose: (IntOffset) -> Pose,
) = cast.drop(2).indices.map { pose(seats[it % seats.size]) }

private fun village(
    picture: StatusBarPicture,
    frame: Int,
    hour: Int,
): SceneShot {
    if (hour in 6..19) {
        val time = if (hour < 17) "day" else "dusk"
        val rest = picture.others(villageSeats) { standing(it.x, frame, false, it.y) }
        return SceneShot(
            "wide-village-$time",
            listOf(stroll(frame, 58, 112, pet = false), stroll(frame + 30, 6, 28, pet = true)) + rest,
        )
    }
    val breath = if (frame / 8 % 2 == 0) 1f else 0.94f
    val sleeping =
        listOf(58 to 0, 116 to 12).flatMap { (x, offset) ->
            val rise = (frame + offset) / 2 % 12
            listOf(
                Dot(x + rise / 3, 34 - rise, Glow.Sleep, 4),
                Dot(x + 2 + rise / 3, 35 - rise, Glow.Sleep),
                Dot(x + 1 + rise / 3, 36 - rise, Glow.Sleep),
                Dot(x + rise / 3, 37 - rise, Glow.Sleep, 4),
            )
        }
    val rest = picture.others(villageSeats) { Pose(it.x, it.y, EYES_CLOSED, squash = breath - 0.12f) }
    return SceneShot(
        "wide-village-night",
        listOf(
            Pose(32, frame = EYES_CLOSED, squash = breath - 0.12f),
            Pose(92, frame = EYES_CLOSED, squash = breath - 0.16f),
        ) + rest,
        dots = sleeping,
    )
}

private fun retired(
    picture: StatusBarPicture,
    frame: Int,
): SceneShot {
    val breath = if (frame / 8 % 2 == 0) 1f else 0.95f
    val spring = picture.rest == LimitWindow.Weekly
    val steam =
        (0 until 10).map { i ->
            val rise = (frame + i * 5) % 24
            val sway = abs((rise + i) % 8 - 4) / 2
            val y = if (spring) 54 - rise else 30 - rise
            Dot(8 + i * 16 + sway, y, if (spring) Glow.Steam else Glow.Light, 2, 2)
        }
    val back = backdrop(picture)

    fun bed(i: Int) = bedTop(picture.cast[i].sprite, BLANKET, GROUND)
    return SceneShot(
        back,
        listOf(
            Pose(if (spring) 36 else 24, bed(0), EYES_CLOSED, squash = breath),
            Pose(if (spring) 94 else 106, bed(1), EYES_CLOSED, squash = 1.95f - breath),
        ),
        unseen = picture.cast.size - 2,
        front = "$back-front",
        dots = steam,
    )
}

private fun growth(
    picture: StatusBarPicture,
    frame: Int,
): SceneShot {
    val light =
        (0 until 12).map { i ->
            val rise = (frame * 2 + i * 11) % 44
            Dot(38 + i * 8, 48 - rise, if (i % 2 == 0) Glow.Spark else Glow.Light, 1, 3)
        }
    val jumpers = listOf(52, 84) + picture.others(villageSeats) { Pose(it.x, it.y) }.map { it.x }
    val grounds = listOf(GROUND - 6, GROUND - 6) + List(picture.cast.size - 2) { BACK_GROUND }
    val rows = listOf(GROUND, GROUND) + List(picture.cast.size - 2) { BACK_GROUND }
    return SceneShot(
        "wide-growth",
        jumpers.mapIndexed { i, x -> Pose(x, grounds[i] + hop[(frame + i * 3) % hop.size]) },
        homes = jumpers.mapIndexed { i, x -> Pose(x, rows[i]) },
        dots = light,
    )
}
