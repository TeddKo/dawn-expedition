package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun passive(kind: PassiveKind) = listOf(Passive(kind, 100))

class BlessingTest {
    private val foes = listOf(unit("a", Side.Enemy, hp = 100_000), unit("b", Side.Enemy, hp = 100_000))

    @Test
    fun `번지는 화상은 다른 적에게도 붙는다`() {
        fun burned(passives: List<Passive>): Set<Int> {
            val burner =
                unit("h", Side.Ally, hp = 100_000, skills = listOf(skill("화상", cooldown = 1000)), passives = passives)
            return fight(listOf(burner), foes, 1)
                .events
                .filter { it.kind == EventKind.Damage && it.source == 0 && it.value in 1..30 }
                .map { it.target }
                .toSet()
        }

        assertTrue(burned(passive(PassiveKind.BurnSpread)).size > burned(emptyList()).size)
    }

    @Test
    fun `깨지는 보호막은 적에게 터진다`() {
        fun hits(passives: List<Passive>): Int {
            val guard =
                unit(
                    "h",
                    Side.Ally,
                    hp = 1000,
                    attack = 50,
                    passives =
                        passives + Passive(PassiveKind.StartShield, 1),
                )
            return fight(listOf(guard), foes, 1).events.count {
                it.kind == EventKind.Damage && it.source == 0 &&
                    it.value > 1
            }
        }

        assertTrue(hits(passive(PassiveKind.ShieldBurst)) > hits(emptyList()))
    }

    @Test
    fun `첫 스킬은 두 번 나간다`() {
        fun casts(passives: List<Passive>): Int {
            val hero =
                unit(
                    "h",
                    Side.Ally,
                    hp = 100_000,
                    skills = listOf(skill("적 하나에 100% 피해", cooldown = 2000)),
                    passives = passives,
                )
            return fight(listOf(hero), foes, 1).events.count {
                it.kind == EventKind.Damage && it.source == 0 &&
                    it.value > 0
            }
        }

        val plain =
            fight(listOf(unit("h", Side.Ally, skills = listOf(skill("적 하나에 500% 피해", cooldown = 2000)))), foes, 1)
        assertEquals(1, plain.events.count { it.kind == EventKind.Skill && it.source == 0 })
        assertTrue(casts(passive(PassiveKind.FirstCastTwice)) > casts(emptyList()))
    }

    @Test
    fun `미궁의 축복은 설계의 네 예시를 담는다`() {
        assertTrue(Blessing.entries.map { it.name }.containsAll(listOf("Spread", "Burst", "Echo", "Revival")))
    }
}
