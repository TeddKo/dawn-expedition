package dawn.desktop.settings

import dawn.core.usage.Thresholds

internal val WARNING_RANGE = 20..70
internal val CRITICAL_RANGE = 5..25
internal const val THRESHOLD_GAP = 5

/** 경고 기준 변경. 위험 기준은 5 이상 낮게 유지. */
fun Thresholds.withWarning(value: Int): Thresholds {
    val warning = value.coerceIn(WARNING_RANGE)
    return Thresholds(warning, critical.coerceAtMost(warning - THRESHOLD_GAP))
}

/** 위험 기준 변경. 경고 기준은 5 이상 높게 유지. */
fun Thresholds.withCritical(value: Int): Thresholds {
    val critical = value.coerceIn(CRITICAL_RANGE)
    return Thresholds(warning.coerceAtLeast(critical + THRESHOLD_GAP), critical)
}
