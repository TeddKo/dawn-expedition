package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TraitTest {
    private val team =
        listOf(
            content.heroUnit("priest", 0, "h"),
            content.petUnit("moru", 1, "a", breakthrough = 3),
            content.petUnit("kkamu", 1, "b"),
        )

    private fun trait(name: String) = content.traits.getValue(name)

    @Test
    fun `모든 특성과 성격을 해석`() {
        assertEquals(24, content.traits.size)
        assertEquals(20, content.natures.size)
    }

    @Test
    fun `모르는 특성은 실패`() {
        assertFailsWith<IllegalArgumentException> { parseTrait("달밤의 노래 +3%") }
    }

    @Test
    fun `특성은 대상에만 붙고 합계는 30퍼센트까지`() {
        val result = team.withTraits(listOf(trait("수호의 맹세"), trait("굳은 인연")))
        assertEquals(0, result[0].mods.hp)
        assertEquals(13, result[1].mods.hp)
        assertEquals(0, result[2].mods.hp)
        val many = List(10) { trait("굳은 인연") }
        assertEquals(30, team.withTraits(many)[1].mods.attack)
    }

    @Test
    fun `팀 효과는 원정대장에게만, 나머지는 모두에게`() {
        val result = team.withTraits(listOf(trait("불굴"), trait("담대함")))
        assertTrue(result[0].passives.any { it.kind == PassiveKind.LateAttack })
        assertTrue(result[1].passives.none { it.kind == PassiveKind.LateAttack })
        assertTrue(result.all { u -> u.passives.any { it.kind == PassiveKind.BossDamage } })
    }

    @Test
    fun `돈과 성장 특성은 전투에 아무것도 더하지 않음`() {
        assertEquals(Mods(), trait("새벽잠 없는 자").mods)
    }

    @Test
    fun `은밀은 3초 동안 공격받지 않고 신중함은 피해를 줄임`() {
        val foe = unit("e", Side.Enemy, hp = 100_000, attack = 100)
        val a = unit("a", Side.Ally, hp = 100_000, attack = 0)
        val hidden = listOf(a).withTraits(emptyList(), mapOf("a" to content.natures.getValue("은밀")))
        val first = fight(hidden, listOf(foe), 1).events.first { it.kind == EventKind.Damage && it.target == 0 }
        assertTrue(first.tick > 30)
        val half = listOf(a).withTraits(emptyList(), mapOf("a" to content.natures.getValue("경계심")))
        val hits = fight(half, listOf(foe), 1).events.filter { it.kind == EventKind.Damage && it.target == 0 }
        assertTrue(hits[0].value < hits[1].value * 6 / 10)
    }

    @Test
    fun `느림보는 첫 행동이 늦고 의연은 피해가 고정`() {
        val foe = unit("e", Side.Enemy, hp = 100_000, attack = 100, role = Role.Attack)
        val a = unit("a", Side.Ally, hp = 100_000, attack = 100)
        val slow = listOf(a).withTraits(emptyList(), mapOf("a" to content.natures.getValue("느림보")))
        assertEquals(30, fight(slow, listOf(foe), 1).events.first { it.source == 0 }.tick)
        val steady = listOf(a).withTraits(emptyList(), mapOf("a" to content.natures.getValue("의연")))
        val hits = fight(steady, listOf(foe), 1).events.filter { it.kind == EventKind.Damage && it.target == 0 }
        assertTrue(hits.all { it.value == 96L || it.value == 144L }, "${hits.map { it.value }.toSet()}")
    }

    @Test
    fun `돌파는 한 단계에 5퍼센트`() {
        assertEquals(content.petUnit("moru", 1, "a").stats.hp * 115 / 100, team[1].stats.hp)
    }
}
