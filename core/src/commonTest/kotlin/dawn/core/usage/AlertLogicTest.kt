package dawn.core.usage

import kotlin.test.Test
import kotlin.test.assertEquals

class AlertLogicTest {
    private val hour = 3_600_000L
    private val now = 1_000 * hour
    private val id = LimitId(Tool.Codex, LimitWindow.Weekly)

    private fun reading(
        used: Double,
        resetsAt: Long = now + 5 * hour,
    ) = LimitReading(id, used, resetsAt, readAt = now)

    private fun alerts(
        reading: LimitReading,
        sent: Set<SentAlert> = emptySet(),
        enabled: Set<AlertKind> = AlertKind.entries.toSet(),
    ) = newAlerts(listOf(reading), enabled, sent, Thresholds(), now)

    @Test
    fun `같은 창에서는 종류마다 한 번만 알리고 리셋 시각이 바뀌면 다시 알린다`() {
        val first = alerts(reading(75.0))
        assertEquals(listOf(SentAlert(id, AlertKind.Warning, now + 5 * hour)), first)
        assertEquals(emptyList(), alerts(reading(80.0), first.toSet()))
        val next = reading(75.0, resetsAt = now + 6 * hour)
        assertEquals(listOf(AlertKind.Warning), alerts(next, first.toSet()).map { it.kind })
    }

    @Test
    fun `리셋 시각이 5분 이내로 달라지면 같은 창으로 본다`() {
        val first = alerts(reading(75.0)).toSet()
        val minute = hour / 60
        assertEquals(emptyList(), alerts(reading(75.0, resetsAt = now + 5 * hour + 5 * minute), first))
        assertEquals(emptyList(), alerts(reading(75.0, resetsAt = now + 5 * hour - 5 * minute), first))
        assertEquals(1, alerts(reading(75.0, resetsAt = now + 5 * hour + 5 * minute + 1), first).size)
    }

    @Test
    fun `위험을 알릴 때 경고는 함께 알리지 않는다`() {
        val critical = alerts(reading(95.0))
        assertEquals(listOf(AlertKind.Critical), critical.map { it.kind })
        assertEquals(emptyList(), alerts(reading(96.0), critical.toSet()))
    }

    @Test
    fun `빠른 소모와 리셋 전 미사용을 알린다`() {
        assertEquals(
            listOf(AlertKind.BurningFast),
            alerts(reading(60.0, resetsAt = now + 120 * hour)).map { it.kind },
        )
        assertEquals(
            listOf(AlertKind.UseItOrLoseIt),
            alerts(reading(10.0, resetsAt = now + 2 * hour)).map { it.kind },
        )
    }

    @Test
    fun `꺼진 종류는 알리지 않는다`() {
        assertEquals(emptyList(), alerts(reading(95.0, resetsAt = now + 160 * hour), enabled = emptySet()))
        assertEquals(
            listOf(AlertKind.Warning),
            alerts(reading(95.0), enabled = setOf(AlertKind.Warning)).map { it.kind },
        )
    }
}
