package dawn.core.statusbar

import dawn.core.usage.HealthLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RotationLogicTest {
    private val well = HealthLevel.Healthy

    private fun seconds(vararg levels: HealthLevel?) = (0..5).map { secondSlotOf(levels.toList(), it) }

    @Test
    fun `둘이면 늘 둘째가 서고 하나면 비운다`() {
        assertEquals(List(6) { 1 }, seconds(well, well))
        assertNull(secondSlotOf(listOf(well), 0))
    }

    @Test
    fun `셋 이상이면 대장을 뺀 나머지가 차례로 둘째 자리에 선다`() = assertEquals(listOf(1, 2, 3, 1, 2, 3), seconds(well, well, well, well))

    @Test
    fun `위험하거나 쓰러진 캐릭터가 차례의 앞에 선다`() {
        assertEquals(listOf(3, 1, 2, 3, 1, 2), seconds(well, well, HealthLevel.Tired, HealthLevel.Critical))
        assertEquals(listOf(2, 1, 3, 2, 1, 3), seconds(well, null, HealthLevel.Down, well))
    }
}
