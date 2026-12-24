package dawn.core.statusbar

import dawn.core.usage.LimitWindow
import kotlin.test.Test
import kotlin.test.assertEquals

private const val HOUR = 3_600_000L

class SceneLogicTest {
    @Test
    fun `스테이지 구간마다 길, 중간보스 터, 깊은 곳, 보스 방`() {
        val keys = listOf(1, 9, 10, 11, 19, 20).map { sceneOf(Activity.Hunting, it) }
        assertEquals(
            listOf("forest-road", "forest-road", "forest-mid", "forest-deep", "forest-deep", "forest-boss"),
            keys,
        )
    }

    @Test
    fun `지역은 20스테이지씩이고 120 뒤에는 처음부터`() {
        val keys = listOf(21, 41, 61, 81, 101, 120, 121).map { sceneOf(Activity.Patrol, it) }
        assertEquals(
            listOf(
                "canyon-road",
                "volcano-road",
                "drowned-road",
                "frost-road",
                "night-road",
                "night-boss",
                "forest-road",
            ),
            keys,
        )
    }

    @Test
    fun `1보다 작은 스테이지는 1`() {
        assertEquals("forest-road", sceneOf(Activity.Onslaught, 0))
        assertEquals("forest-road", sceneOf(Activity.Onslaught, -40))
    }

    @Test
    fun `활동이 장소를 정하는 경우`() {
        assertEquals("canyon-boss", sceneOf(Activity.BossFight, 25))
        assertEquals("growth", sceneOf(Activity.Growth, 25))
        assertEquals("camp", sceneOf(Activity.Upkeep, 25))
        assertEquals("village-night", sceneOf(Activity.Resting, 25))
        assertEquals("rest-ward", sceneOf(Activity.Retired, 25, LimitWindow.Session))
        assertEquals("rest-spring", sceneOf(Activity.Retired, 25, LimitWindow.Weekly))
    }

    @Test
    fun `전투 전에는 한 시간마다 길과 깊은 곳 12곳을 차례로`() {
        assertEquals(List(12) { it * 10 + 1 }, (0..11).map { touringStage(it * HOUR) })
        assertEquals(1, touringStage(12 * HOUR + HOUR - 1))
        assertEquals(111, touringStage(-1))
    }
}
