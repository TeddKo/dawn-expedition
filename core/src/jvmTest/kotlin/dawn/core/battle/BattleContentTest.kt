package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BattleContentTest {
    @Test
    fun `모든 효과 문구를 해석`() {
        assertEquals(12, content.jobs.size)
        assertEquals(40, content.pets.size)
        assertEquals(48, content.beasts.size)
        assertEquals(6, content.midBosses.size)
        assertEquals(6, content.landBosses.size)
        assertEquals(3, content.gates.size)
    }

    @Test
    fun `모르는 효과는 실패`() {
        assertFailsWith<IllegalArgumentException> { skill("적 하나에 100% 피해와 춤 3초") }
        assertFailsWith<IllegalArgumentException> { parsePassive("달이 뜨면 공격 +8%") }
    }

    @Test
    fun `480 스테이지의 적`() {
        var last = 0L
        for (stage in 1..480) {
            val encounter = content.stageEnemies(stage, seed = 1, week = 0)
            assertTrue(encounter.isNotEmpty())
            assertTrue(encounter.all { it.side == Side.Enemy && it.stats.hp > 0 && it.stats.attack > 0 })
            assertEquals(stage % 10 == 0, encounter.any { it.kind == UnitKind.Boss }, "$stage")
            if (stage % 20 == 1) {
                assertTrue(encounter.first().stats.hp >= last / 2)
                last = encounter.first().stats.hp
            }
        }
    }

    @Test
    fun `난이도 규칙`() {
        val mid = content.stageEnemies(10, 1, 0).single()
        val normalMid = content.stageEnemies(130, 1, 0).single()
        assertEquals(mid.skills.size + 1, normalMid.skills.size)
        val hardElite = content.stageEnemies(245, 1, 0)
        assertTrue(hardElite.any { u -> u.skills.any { it.cooldown > 0 } })
        val boss = content.stageEnemies(20, 1, 0).single()
        val hellBoss = content.stageEnemies(380, 1, 0).single()
        assertEquals(boss.skills.size + 1, hellBoss.skills.size)
    }

    @Test
    fun `모든 적과 싸움이 끝남`() {
        val team = listOf(content.heroUnit("priest", 0, "h").scaled(30_000))
        for (stage in 1..480 step 7) {
            assertTrue(fight(team, content.stageEnemies(stage, 2, 0), 3).ticks <= 900)
        }
        for (gate in content.gates.indices) fight(team, content.belmor(0, gate, 3), 3)
    }
}
