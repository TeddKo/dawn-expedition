package dawn.core.usage

private const val SETTLE_MILLIS = 2 * 60_000L
private val unknownEndMillis = LimitWindow.Weekly.minutes * 60_000L

/**
 * 다 쓴 공통 한도나 거절 기록 때문에 [tool]이 쉬는 상태. 일할 수 있으면 null.
 *
 * 원인이 여럿이면 가장 늦게 끝나는 쪽. 거절 뒤에도 토큰이 기록되면 추가 사용량으로 일하는 중이므로 null.
 * 동시에 보낸 요청이 거절 뒤에 끝나는 것은 2분까지 제외.
 * 끝을 모르는 거절은 7일이 지나거나 모델 전용 한도만 다 쓴 때에는 원인에서 제외.
 */
fun retirementOf(
    tool: Tool,
    readings: List<LimitReading>,
    stop: LimitStop?,
    lastUsedAt: Long?,
    now: Long,
): Retirement? {
    val shared = readings.filter { it.id.tool == tool && it.id.model == null && it.usedPercent >= 100 }
    val full = shared.filterNot { it.expired(now) }
    val modelFull =
        readings.any { it.id.tool == tool && it.id.model != null && it.usedPercent >= 100 && !it.expired(now) }
    val refused =
        stop
            ?.takeIf { it.tool == tool }
            ?.takeIf { own ->
                val end = own.resetsAt ?: shared.mapNotNull { it.resetsAt }.filter { it > own.at }.maxOrNull()
                if (end == null) !modelFull && now - own.at < unknownEndMillis else end > now
            }
    val causes =
        full.map { Retirement(it.id.window, it.resetsAt) } +
            listOfNotNull(refused?.let { Retirement(it.window ?: LimitWindow.Session, it.resetsAt) })
    val since = (full.map { it.fullAt ?: it.readAt } + listOfNotNull(refused?.at)).maxOrNull() ?: return null
    if (lastUsedAt != null && lastUsedAt > since + SETTLE_MILLIS) return null
    return causes.filter { it.until != null }.maxByOrNull { it.until ?: 0 } ?: causes.first()
}
