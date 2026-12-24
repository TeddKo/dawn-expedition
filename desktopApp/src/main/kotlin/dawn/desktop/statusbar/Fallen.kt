package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import dawn.core.SPRITE_SIZE

/** 쓰러진 채로 오래 지난 때의 나이. 넘어지는 동작과 먼지가 없음. */
internal const val SETTLED = 100

private const val SUNK = 0.58f
private const val SINKING = 0.75f
private const val LIE_DROP = 3
private const val LYING = -90f
private const val HALF_WAY = -45f
private const val BREATH = 0.04f
private const val DUST_FRAMES = 3

/** `age`는 지금 모습이 된 뒤의 프레임, `rising`은 되살아나 일어나는 중. */
internal data class Fall(
    val down: Boolean,
    val age: Int,
    val rising: Boolean,
)

/** 기록에서 [unit]이 쓰러졌는지와 그렇게 된 때. */
internal fun Reel.fallOf(
    unit: Int,
    time: ReelTime,
): Fall {
    fun lies(beat: Int) = (if (beat < 0) start else beats[beat]).health[unit] <= 0f
    val shown =
        when {
            time.intro -> -1
            time.beat < 0 -> beats.lastIndex
            time.step > 0 -> time.beat
            else -> time.beat - 1
        }
    val down = lies(shown)
    var first = shown
    while (first >= 0 && lies(first - 1) == down) first--
    val age = if (first < 0) SETTLED else time.at - (REEL_INTRO + first * BEAT_FRAMES + 1)
    return Fall(down, age, rising = !down && first >= 0 && age < BEAT_FRAMES)
}

/** 쓰러진 모습. 사람은 뒤로 눕고 마물은 주저앉음. */
internal fun downPose(
    home: IntOffset,
    monster: Boolean,
    age: Int,
    breath: Int = 0,
): Pose =
    if (monster) {
        val squash = if (age == 0) SINKING else SUNK - breath * BREATH
        Pose(home.x, home.y, EYES_CLOSED_FRAME, squash = squash, down = true)
    } else {
        Pose(
            home.x,
            home.y + if (age == 0) 1 else LIE_DROP,
            EYES_CLOSED_FRAME,
            squash = 1f - (breath + 1) * BREATH,
            turn = if (age == 0) HALF_WAY else LYING,
            down = true,
        )
    }

/** 되살아나 몸을 일으키는 모습. */
internal fun risingPose(
    home: IntOffset,
    monster: Boolean,
) = if (monster) {
    Pose(home.x, home.y, squash = SINKING)
} else {
    Pose(home.x, home.y + 1, turn = HALF_WAY)
}

/** 쓰러진 적. 주저앉은 채 남음. */
internal fun Foe.sunk(age: Int) = copy(frame = EYES_CLOSED_FRAME, squash = if (age == 0) SINKING else SUNK, down = true)

/** 넘어지는 순간 발밑에 이는 먼지. */
internal fun dust(
    x: Int,
    y: Int,
    side: Int,
    age: Int,
): List<Dot> =
    if (age !in 0 until DUST_FRAMES) {
        emptyList()
    } else {
        val bottom = y + side - 3 - age * 2
        val size = DUST_FRAMES - age + 1
        listOf(x - age * 3, x + side / 4 - age, x + side * 3 / 4 + age, x + side + age * 3 - size)
            .map { Dot(it, bottom, Glow.Steam, size, size) }
    }

/** 되살아나는 순간의 빛. */
internal fun sparkle(
    x: Int,
    y: Int,
    age: Int,
): List<Dot> = (0 until 4).map { Dot(x + 5 + it * 7, y + SPRITE_SIZE - 6 - age * 5 - it % 2 * 4, Glow.Light, 2, 4) }

/** 한 변이 [side]인 그림에 두른 보호막과 지속 피해의 표시. */
internal fun markDots(
    marks: Set<Mark>,
    x: Int,
    y: Int,
    side: Int,
    frame: Int,
): List<Dot> {
    fun dot(
        left: Int,
        top: Int,
        glow: Glow,
        width: Int,
        height: Int,
    ) = Dot(x + left * side / SPRITE_SIZE, y + top * side / SPRITE_SIZE, glow, width, height)

    // 밝은 배경에서도 보이게 방울은 어두운 테두리를 먼저 그림.
    fun drop(
        left: Int,
        top: Int,
        glow: Glow,
        width: Int,
        height: Int,
    ): List<Dot> {
        val inner = dot(left, top, glow, width, height)
        return listOf(Dot(inner.x - 1, inner.y - 1, Glow.SweatEdge, width + 2, height + 2), inner)
    }
    return marks.flatMap { mark ->
        when (mark) {
            // 몸 양옆을 감싸는 두 괄호.
            Mark.Shield -> {
                listOf(2 to 4, 29 to 26).flatMap { (edge, inner) ->
                    listOf(
                        dot(edge, 10, Glow.Shield, 1, side / 2),
                        dot(inner, 8, Glow.Shield, 4, 2),
                        dot(inner, 26, Glow.Shield, 4, 2),
                    )
                }
            }

            // 발밑에서 일렁이는 불씨 셋.
            Mark.Burn -> {
                listOf(5, 14, 23).flatMapIndexed { i, left ->
                    val high = (frame / 2 + i) % 3
                    listOf(
                        dot(left, 26 - high * 2, Glow.Flame, 4, 4 + high),
                        dot(left + 2, 28 - high, Glow.FlameCore, 2, 2),
                    )
                }
            }

            // 머리 쪽으로 오르는 방울.
            Mark.Poison -> {
                (0 until 3).flatMap { drop(20 + it * 4, 20 - (frame + it * 5) % 12, Glow.Poison, 2, 2) }
            }

            // 아래로 떨어지는 핏방울.
            Mark.Bleed -> {
                (0 until 3).flatMap { drop(3 + it * 4, 16 + (frame * 2 + it * 5) % 12, Glow.Blood, 1, 3) }
            }
        }
    }
}
