package dawn.core.usage

import kotlinx.serialization.Serializable

/** 사용량을 읽는 도구. */
enum class Tool { Claude, Codex, Kimi, Grok, Copilot }

/** 한도가 다시 차는 창. */
enum class LimitWindow(
    val minutes: Long,
) {
    Session(300),
    Weekly(10_080),
    Monthly(43_200),
}

/** 이보다 전에 읽은 한도는 오래된 값. */
const val STALE_MILLIS = 60 * 60_000L

/** 한도 하나의 식별자. `model`은 모델 전용 한도의 이름. */
@Serializable
data class LimitId(
    val tool: Tool,
    val window: LimitWindow,
    val model: String? = null,
)

/** 기록에서 읽은 한도 값. 시각은 epoch 밀리초. */
@Serializable
data class LimitReading(
    val id: LimitId,
    val usedPercent: Double,
    val resetsAt: Long?,
    val readAt: Long,
    val fullAt: Long? = null,
)

/** 읽은 지 [STALE_MILLIS]가 지난 값인지 여부. */
fun LimitReading.stale(now: Long): Boolean = now - readAt > STALE_MILLIS

/**
 * 리셋 시각이 지난 오래된 Claude 값인지 여부. 지금 남은 양을 알 수 없음.
 *
 * Claude 한도는 상태줄이 실행될 때만 새로 오므로, 리셋 뒤에 다른 곳에서 얼마나 썼는지 알 수 없음.
 */
fun LimitReading.outdated(now: Long): Boolean = id.tool == Tool.Claude && expired(now) && stale(now)

/** 도구가 스스로 남긴 거절 기록. 도구가 알려 주지 않은 창과 리셋 시각은 null. */
@Serializable
data class LimitStop(
    val tool: Tool,
    val at: Long,
    val window: LimitWindow? = null,
    val resetsAt: Long? = null,
)

/** 도구가 쉬는 이유인 한도 창과 끝나는 시각. 끝을 모르면 `until`은 null. */
data class Retirement(
    val window: LimitWindow,
    val until: Long?,
)

/** 캐릭터에 연결하려고 고른 한도. 도구는 그 캐릭터의 도구. */
@Serializable
data class LimitChoice(
    val window: LimitWindow,
    val model: String? = null,
)

/** 원정대장과 환수에 연결한 한도. */
@Serializable
data class Assignment(
    val hero: LimitChoice = LimitChoice(window = LimitWindow.Weekly),
    val pet: LimitChoice = LimitChoice(window = LimitWindow.Session),
)

/** 경고와 위험으로 보는 남은 비율. */
@Serializable
data class Thresholds(
    val warning: Int = 30,
    val critical: Int = 10,
)

/** 기력 단계. */
enum class HealthLevel { Healthy, Tired, Critical, Down }

/** 화면에 보여줄 캐릭터의 기력. */
data class Health(
    val id: LimitId,
    val leftPercent: Int,
    val level: HealthLevel,
    val resetsAt: Long?,
    val readAt: Long,
)
