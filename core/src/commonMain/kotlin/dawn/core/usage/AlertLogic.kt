package dawn.core.usage

import kotlinx.serialization.Serializable
import kotlin.math.abs

/** 리셋 시각 차이를 같은 한도 창으로 보는 폭. */
const val RESET_SHIFT_MILLIS = 5 * 60_000L

/** 알림 종류. */
enum class AlertKind { Warning, Critical, BurningFast, UseItOrLoseIt }

/** 보낸 알림. 리셋 시각 차이가 5분 이내면 같은 한도 창. */
@Serializable
data class SentAlert(
    val id: LimitId,
    val kind: AlertKind,
    val resetsAt: Long?,
)

/** 켜 둔 종류 가운데 아직 보내지 않은 알림 목록. */
fun newAlerts(
    readings: List<LimitReading>,
    enabled: Set<AlertKind>,
    sent: Set<SentAlert>,
    thresholds: Thresholds,
    now: Long,
): List<SentAlert> =
    readings.filterNot { it.outdated(now) }.flatMap { reading ->
        val left = leftPercent(reading, now)
        val low =
            when {
                left <= thresholds.critical && AlertKind.Critical in enabled -> AlertKind.Critical
                left <= thresholds.warning -> AlertKind.Warning
                else -> null
            }
        listOfNotNull(
            low,
            AlertKind.BurningFast.takeIf { paceOf(reading, now)?.runsOutAt != null },
            AlertKind.UseItOrLoseIt.takeIf { useItOrLoseIt(reading, left, now) },
        ).filter { it in enabled }
            .map { SentAlert(reading.id, it, reading.resetsAt) }
            .filterNot { alert -> sent.any { it.sameWindowAs(alert) } }
    }

private fun SentAlert.sameWindowAs(other: SentAlert): Boolean =
    id == other.id &&
        kind == other.kind &&
        if (resetsAt == null || other.resetsAt == null) {
            resetsAt == other.resetsAt
        } else {
            abs(resetsAt - other.resetsAt) <= RESET_SHIFT_MILLIS
        }
