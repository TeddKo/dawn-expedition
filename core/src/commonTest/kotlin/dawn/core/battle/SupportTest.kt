package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SupportTest {
    private val foe = unit("e", Side.Enemy, hp = 100_000, attack = 100)

    private fun damageTo(
        result: BattleResult,
        index: Int,
    ) = result.events.filter { it.kind == EventKind.Damage && it.target == index }

    @Test
    fun `대신 맞는 아군이 단일 공격을 받음`() {
        val guard =
            unit("g", Side.Ally, hp = 100_000, row = Row.Back, skills = listOf(skill("4초 동안 팀 대신 맞고 자신에게 보호막 1%")))
        val weak = unit("w", Side.Ally, hp = 100_000)
        val hits = fight(listOf(weak, guard), listOf(foe), 1).events
        val from = hits.first { it.kind == EventKind.Status && it.value == ActionKind.Guard.ordinal.toLong() }.tick
        val after = hits.filter { it.kind == EventKind.Damage && it.source == 2 && it.tick in from + 1..from + 25 }
        assertTrue(after.isNotEmpty())
        assertTrue(after.all { it.target == 1 }, "$after")
    }

    @Test
    fun `되돌림은 때린 적에게 피해`() {
        val mirror = unit("m", Side.Ally, hp = 100_000, attack = 0, skills = listOf(skill("받은 피해의 50%를 되돌림")))
        assertTrue(damageTo(fight(listOf(mirror), listOf(foe), 1), 1).isNotEmpty())
    }

    @Test
    fun `쓰러진 아군을 전투당 한 번 일으킴`() {
        val glass = unit("g", Side.Ally, hp = 50, attack = 0)
        val revive = skill("전투당 한 번 쓰러진 아군 하나를 체력 25%로 일으킴")
        val priest = unit("p", Side.Ally, hp = 100_000, attack = 0, row = Row.Back, skills = listOf(revive))
        val events = fight(listOf(glass, priest), listOf(foe), 1).events
        assertEquals(1, events.count { it.kind == EventKind.Revive })
    }

    @Test
    fun `해로운 효과 제거는 지속 피해를 끊음`() {
        val poison = skill("팀 전체에 30초 동안 초당 10% 지속 피해", cooldown = 600, foe = true)
        val boss = unit("b", Side.Enemy, hp = 1_000_000, attack = 10, kind = UnitKind.Boss, skills = listOf(poison))

        fun dots(skills: List<Skill>): Int {
            val team = listOf(unit("a", Side.Ally, hp = 100_000, attack = 0, skills = skills))
            return damageTo(fight(team, listOf(boss), 1), 0).size
        }
        assertTrue(dots(listOf(skill("해로운 효과 모두 제거"))) < dots(emptyList()))
    }

    @Test
    fun `패배 원인은 코드와 값`() {
        val idle = fight(listOf(unit("a", Side.Ally, attack = 0)), listOf(unit("e", Side.Enemy, attack = 0)), 1)
        assertEquals(DefeatReason(DefeatCode.TimeUp, mapOf("seconds" to "60")), idle.reason)
    }

    @Test
    fun `규칙은 시간 제한, 회복 감소, 되살아남을 바꿈`() {
        val idle = unit("e", Side.Enemy, attack = 0)
        val short = fight(listOf(unit("a", Side.Ally, attack = 0)), listOf(idle), 1, BattleRules(timeLimit = 300))
        assertEquals(300, short.ticks)

        val weak = unit("e", Side.Enemy, hp = 100, attack = 0)
        val again = fight(listOf(unit("a", Side.Ally)), listOf(weak), 1, BattleRules(enemyRevive = true))
        assertEquals(2, again.events.count { it.kind == EventKind.Down })
        assertEquals(Side.Ally, again.winner)

        val team = listOf(unit("t", Side.Ally, hp = 5000), unit("h", Side.Ally, role = Role.Healer, row = Row.Back))

        fun healed(rules: BattleRules) =
            fight(team, listOf(foe), 3, rules).events.first { it.kind == EventKind.Heal }.value
        assertTrue(healed(BattleRules(allyHealPercent = 50)) < healed(BattleRules()))
    }

    @Test
    fun `체력과 신성력을 이어받고 돌려줌`() {
        val team = listOf(unit("a", Side.Ally), unit("d", Side.Ally))
        val start = mapOf("a" to Vitals(5_000, 70), "d" to Vitals(0, 0))
        val weak = unit("e", Side.Enemy, hp = 1, attack = 0)
        val result = fight(team, listOf(weak), 1, BattleRules(start = start))
        assertEquals(5_000, result.allies.getValue("a").hp)
        assertTrue(result.allies.getValue("a").energy >= 70)
        assertEquals(0, result.allies.getValue("d").hp)
    }
}
