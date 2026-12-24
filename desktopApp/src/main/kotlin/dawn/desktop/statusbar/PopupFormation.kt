package dawn.desktop.statusbar

import androidx.compose.ui.unit.IntOffset
import dawn.core.SPRITE_SIZE
import dawn.desktop.ui.SCENE_WIDTH

/** 앞줄의 그림 위쪽 좌표. 발이 y=62. */
internal const val GROUND = 32

/** 뒷줄의 그림 위쪽 좌표. */
internal const val BACK_GROUND = 14

internal const val HERO_HOME = 40
internal const val PET_HOME = 6

private fun back(vararg xs: Int) = xs.map { IntOffset(it, BACK_GROUND) }

private fun front(vararg xs: Int) = xs.map { IntOffset(it, GROUND) }

/**
 * 걷고 싸울 때 [count]명이 서는 자리. 0번이 원정대장, 1번이 환수.
 *
 * 셋부터는 앞줄과 뒷줄로 엇갈려 서서 얼굴이 가리지 않음.
 */
internal fun formationOf(count: Int): List<IntOffset> =
    when (count) {
        1, 2 -> {
            front(HERO_HOME, PET_HOME).take(count)
        }

        3 -> {
            front(36, 2) + back(19)
        }

        4 -> {
            front(36, 2) + back(53, 19)
        }

        5 -> {
            front(56, 29, 2) + back(42, 15)
        }

        6 -> {
            front(56, 29, 2) + back(69, 42, 15)
        }

        7 -> {
            front(62, 42, 22, 2) + back(52, 32, 12)
        }

        else -> {
            front(62, 42, 22, 2) + back(72, 52, 32, 12) +
                List((count - 8).coerceAtLeast(0)) { IntOffset(2, BACK_GROUND) }
        }
    }

private const val DUEL_STEP = 15
private const val DUEL_LEFT = 2

/** 적이 셋을 넘을 때의 원정대 [count]명 자리. 0번이 원정대장이고 왼쪽 절반만 씀. */
internal fun duelPartyOf(count: Int): List<IntOffset> {
    val behind = count / 2
    val ahead = count - behind

    fun xs(
        size: Int,
        left: Int,
    ) = IntArray(size) { left + (size - 1 - it) * DUEL_STEP }
    return front(*xs(ahead, DUEL_LEFT)) + back(*xs(behind, DUEL_LEFT + DUEL_STEP / 2))
}

/** [duelPartyOf]를 좌우로 뒤집은 적 [count]의 자리. 뒷줄이 먼저라 그리는 순서가 뒤에서 앞. */
internal fun duelFoesOf(count: Int): List<IntOffset> =
    duelPartyOf(count)
        .sortedBy { it.y }
        .map { IntOffset(SCENE_WIDTH - SPRITE_SIZE - it.x, it.y) }
