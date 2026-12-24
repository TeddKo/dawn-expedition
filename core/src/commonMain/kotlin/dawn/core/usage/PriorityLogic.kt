package dawn.core.usage

private const val MILLIS_PER_MINUTE = 60_000L
private const val USE_SOON_MILLIS = 24 * 60 * MILLIS_PER_MINUTE
private const val USE_SOON_LEFT_PERCENT = 50

/** 창을 고르게 썼을 때와 지금 속도의 비교. `runsOutAt`은 리셋 전에 떨어질 시각. */
data class Pace(
    val evenUsedPercent: Double,
    val projectedUsedPercent: Double,
    val runsOutAt: Long?,
)

/** 먼저 볼 이유. 선언 순서가 급한 순서. */
enum class PriorityKind { RunningOut, UseItOrLoseIt, UsedUp }

/** 먼저 볼 한도 하나. */
data class PriorityItem(
    val kind: PriorityKind,
    val reading: LimitReading,
    val leftPercent: Int,
    val runsOutAt: Long?,
)

/** 사용 속도. 창의 1%가 지나기 전이나 리셋 뒤, 다 쓴 뒤에는 null. */
fun paceOf(
    reading: LimitReading,
    now: Long,
): Pace? {
    val resetsAt = reading.resetsAt ?: return null
    val length = reading.id.window.minutes * MILLIS_PER_MINUTE
    val start = resetsAt - length
    val elapsed = now - start
    val used = reading.usedPercent
    if (elapsed < length / 100 || now >= resetsAt || used >= 100) return null
    val projected = used * length / elapsed
    val runsOutAt = if (projected > 100) start + (elapsed * 100 / used).toLong() else null
    return Pace(100.0 * elapsed / length, projected, runsOutAt)
}

/** 먼저 볼 한도를 급한 순서로 정렬한 목록. */
fun prioritize(
    readings: List<LimitReading>,
    thresholds: Thresholds,
    now: Long,
): List<PriorityItem> =
    readings
        .filterNot { it.outdated(now) }
        .mapNotNull { reading ->
            val left = leftPercent(reading, now)
            val runsOutAt = paceOf(reading, now)?.runsOutAt
            val kind =
                when {
                    left == 0 -> PriorityKind.UsedUp
                    left <= thresholds.warning || runsOutAt != null -> PriorityKind.RunningOut
                    useItOrLoseIt(reading, left, now) -> PriorityKind.UseItOrLoseIt
                    else -> return@mapNotNull null
                }
            PriorityItem(kind, reading, left, runsOutAt)
        }.sortedWith(compareBy({ it.kind }, { it.runsOutAt ?: it.reading.resetsAt ?: Long.MAX_VALUE }))

internal fun useItOrLoseIt(
    reading: LimitReading,
    left: Int,
    now: Long,
): Boolean {
    val resetsAt = reading.resetsAt ?: return false
    return reading.id.window == LimitWindow.Weekly &&
        left > USE_SOON_LEFT_PERCENT &&
        resetsAt - now in 1..USE_SOON_MILLIS
}
