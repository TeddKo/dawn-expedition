package dawn.core.usage

import kotlin.math.abs
import kotlin.math.ceil

private const val FLOAT_SLACK = 1e-9

/** 창 길이(분)에 해당하는 한도 창. */
fun windowOf(minutes: Long): LimitWindow? = LimitWindow.entries.find { it.minutes == minutes }

/**
 * 같은 한도의 이전 값과 새로 읽은 값 가운데 남길 값.
 *
 * 리셋이 늦은 창을 우선하고, 같은 창에서는 사용률이 높은 값을 우선.
 * 리셋 시각을 모르면 [next].
 */
fun mergeReading(
    previous: LimitReading?,
    next: LimitReading,
): LimitReading {
    if (previous == null) return next
    val before = previous.resetsAt ?: return next
    val after = next.resetsAt ?: return next
    return when {
        after - before > RESET_SHIFT_MILLIS -> next
        before - after > RESET_SHIFT_MILLIS -> previous
        previous.usedPercent > next.usedPercent -> previous
        else -> next
    }
}

/** 100% 이상인 [next]에 그 창에서 처음 100%를 읽은 시각을 붙인 값. */
fun withFullAt(
    previous: LimitReading?,
    next: LimitReading,
): LimitReading {
    if (next.usedPercent < 100) return next.copy(fullAt = null)
    val since = previous?.takeIf { it.usedPercent >= 100 && sameWindow(it.resetsAt, next.resetsAt) }
    return next.copy(fullAt = since?.let { it.fullAt ?: it.readAt } ?: next.readAt)
}

private fun sameWindow(
    before: Long?,
    after: Long?,
): Boolean = if (before == null || after == null) before == after else abs(after - before) <= RESET_SHIFT_MILLIS

/** 남은 비율. 리셋 시각이 지난 값은 100. */
fun leftPercent(
    reading: LimitReading,
    now: Long,
): Int =
    if (reading.expired(now)) {
        100
    } else {
        ceil(100 - reading.usedPercent - FLOAT_SLACK).toInt().coerceIn(0, 100)
    }

/** [tool]에서 고른 한도의 기력. 없으면 같은 도구의 모델 구분 없는 한도를 사용. */
fun healthOf(
    choice: LimitChoice,
    tool: Tool,
    readings: List<LimitReading>,
    thresholds: Thresholds,
    now: Long,
): Health? {
    val known = readings.filterNot { it.outdated(now) }
    val reading =
        known.find { it.id == LimitId(tool, choice.window, choice.model) }
            ?: known
                .filter { it.id.tool == tool && it.id.model == null }
                .minByOrNull { it.id.window != choice.window }
            ?: return null
    val left = leftPercent(reading, now)
    val level =
        when {
            left == 0 -> HealthLevel.Down
            left <= thresholds.critical -> HealthLevel.Critical
            left <= thresholds.warning -> HealthLevel.Tired
            else -> HealthLevel.Healthy
        }
    return Health(reading.id, left, level, reading.resetsAt.takeUnless { reading.expired(now) }, reading.readAt)
}

internal fun LimitReading.expired(now: Long): Boolean = resetsAt != null && resetsAt <= now
