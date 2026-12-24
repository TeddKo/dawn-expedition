package dawn.core.statusbar

/** 원정대의 활동. 앞에 있을수록 우선. */
enum class Activity { BossFight, Growth, Retired, Onslaught, Hunting, Patrol, Upkeep, Resting }

/** 활동을 정하는 값. 시각은 epoch 밀리초. */
data class ActivityInput(
    val recentTokens: Long,
    val usualPace: Long,
    val lastUsedAt: Long?,
    val inBossFight: Boolean,
    val growthStartedAt: Long?,
    val now: Long,
    val retired: Boolean = false,
)

/** 지금 활동과 시작한 시각. */
data class ActivityState(
    val activity: Activity,
    val since: Long,
)

private const val FEW_BUCKETS = 30
private const val DEFAULT_PACE = 2_000_000L

/** 성장 동작이 이어지는 시간. */
const val GROWTH_MILLIS = 10_000L
private const val HOLD_MILLIS = 2 * 60_000L
private const val UPKEEP_MILLIS = 10 * 60_000L
private const val RESTING_MILLIS = 30 * 60_000L

private val paced = setOf(Activity.Onslaught, Activity.Hunting, Activity.Patrol)

/** 토큰을 쓴 10분 구간 합계의 중앙값. 구간이 30개보다 적으면 200만. */
fun usualPace(buckets: List<Long>): Long {
    if (buckets.size < FEW_BUCKETS) return DEFAULT_PACE
    val sorted = buckets.sorted()
    return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
}

/** 다음 활동. 맹공, 사냥, 순찰 사이는 [previous]를 2분 동안 유지. */
fun activityOf(
    input: ActivityInput,
    previous: ActivityState?,
): ActivityState {
    val next = target(input)
    if (previous?.activity == next) return previous
    val held =
        previous != null &&
            previous.activity in paced &&
            next in paced &&
            input.now - previous.since in 0 until HOLD_MILLIS
    return if (held) previous else ActivityState(next, input.now)
}

private fun target(input: ActivityInput): Activity {
    val growing = input.growthStartedAt?.let { input.now - it in 0 until GROWTH_MILLIS } == true
    val quiet = input.lastUsedAt?.let { input.now - it }
    return when {
        input.inBossFight -> Activity.BossFight
        growing -> Activity.Growth
        input.retired -> Activity.Retired
        quiet == null || quiet > RESTING_MILLIS -> Activity.Resting
        quiet > UPKEEP_MILLIS -> Activity.Upkeep
        input.recentTokens >= input.usualPace * 2 -> Activity.Onslaught
        input.recentTokens * 2 >= input.usualPace -> Activity.Hunting
        else -> Activity.Patrol
    }
}
