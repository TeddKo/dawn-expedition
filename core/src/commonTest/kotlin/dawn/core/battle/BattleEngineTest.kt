package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BattleEngineTest {
    private val a = unit("a", Side.Ally)
    private val weak = unit("e", Side.Enemy, hp = 100, attack = 1)

    @Test
    fun `같은 시드는 같은 결과`() {
        val enemy = unit("e", Side.Enemy)
        assertEquals(fight(listOf(a), listOf(enemy), 7), fight(listOf(a), listOf(enemy), 7))
    }

    @Test
    fun `약한 적을 이기면 패배 원인이 없음`() {
        val result = fight(listOf(a), listOf(weak), 1)
        assertEquals(Side.Ally, result.winner)
        assertNull(result.reason)
    }

    @Test
    fun `60초 안에 못 끝내면 패배`() {
        val result = fight(listOf(unit("a", Side.Ally, attack = 0)), listOf(unit("e", Side.Enemy, attack = 0)), 1)
        assertEquals(Side.Enemy, result.winner)
        assertEquals(600, result.ticks)
        assertEquals(DefeatCode.TimeUp, result.reason?.code)
    }

    @Test
    fun `보스전은 90초이고 60초에 광폭화`() {
        val boss = unit("b", Side.Enemy, hp = 1_000_000, attack = 1, kind = UnitKind.Boss)
        val result = fight(listOf(unit("a", Side.Ally, hp = 1_000_000, attack = 1)), listOf(boss), 1)
        assertEquals(900, result.ticks)
        assertEquals(600, result.events.single { it.kind == EventKind.Enrage }.tick)
    }

    @Test
    fun `불 숲 수정 번개 바람의 상성`() {
        assertEquals(125, elementPercent(Element.Forest, Element.Crystal))
        assertEquals(125, elementPercent(Element.Flame, Element.Forest))
        assertEquals(80, elementPercent(Element.Crystal, Element.Forest))
        assertEquals(100, elementPercent(Element.Forest, Element.Wind))
    }

    @Test
    fun `속성이 모두 다르면 체력, 겹치면 그 속성의 공격`() {
        val mixed = listOf(Element.Forest, Element.Wind, Element.Flame).map { unit("$it", Side.Ally, element = it) }
        assertEquals(TeamBonus(hp = 10, attackElement = null), teamBonus(mixed))
        val twin = listOf(mixed[0], mixed[0], mixed[1])
        assertEquals(TeamBonus(hp = 0, attackElement = Element.Forest), teamBonus(twin))
        val hero = unit("h", Side.Ally, kind = UnitKind.Hero)
        assertEquals(TeamBonus(0, null), teamBonus(mixed.take(2) + hero))
    }

    @Test
    fun `원정대장은 신성력 50에서 시작해 1초에 5씩 참`() {
        val cast = skill("적 하나에 100% 피해", cost = 60)
        val hero = unit("h", Side.Ally, attack = 0, kind = UnitKind.Hero, skills = listOf(cast))
        val enemy = unit("e", Side.Enemy, hp = 100_000, attack = 0)
        val first = fight(listOf(hero), listOf(enemy), 1).events.first { it.kind == EventKind.Skill }
        assertEquals(20, first.tick)
    }

    @Test
    fun `환수는 행동 넷 뒤에 고유 기술`() {
        val pet = unit("p", Side.Ally, attack = 1, skills = listOf(skill("적 하나에 100% 피해", cost = 100)))
        val enemy = unit("e", Side.Enemy, hp = 100_000, attack = 0)
        val events = fight(listOf(pet), listOf(enemy), 1).events.filter { it.source == 0 }
        assertEquals(4, events.indexOfFirst { it.kind == EventKind.Skill })
    }

    @Test
    fun `치유는 다친 아군을 회복`() {
        val tank = unit("t", Side.Ally, hp = 5000, role = Role.Guard)
        val healer = unit("h", Side.Ally, role = Role.Healer, row = Row.Back)
        val events = fight(listOf(tank, healer), listOf(unit("e", Side.Enemy, hp = 3000)), 3).events
        assertTrue(events.any { it.kind == EventKind.Heal && it.source == 1 })
    }

    @Test
    fun `무력화하면 큰 기술이 취소`() {
        val big = skill("팀 전체에 250% 피해", telegraph = true, foe = true)
        val boss = unit("b", Side.Enemy, hp = 100_000, attack = 100, kind = UnitKind.Boss, skills = listOf(big))
        val binder = skill("적 하나를 2초 묶고 무력화 100", cost = 0, cooldown = 1)
        val result = fight(listOf(unit("a", Side.Ally, hp = 100_000, skills = listOf(binder))), listOf(boss), 1)
        assertTrue(result.events.any { it.kind == EventKind.Stagger })
        assertTrue(result.events.none { it.kind == EventKind.Skill && it.source == 1 })
    }

    @Test
    fun `국면 기술은 체력 절반 아래에서만`() {
        val phase = skill("팀 전체에 60% 피해", below = 50, foe = true)
        val boss = unit("b", Side.Enemy, hp = 2000, attack = 1, kind = UnitKind.Boss, skills = listOf(phase))
        val result = fight(listOf(unit("a", Side.Ally)), listOf(boss), 1)
        var dealt = 0L
        for (e in result.events) {
            if (e.kind == EventKind.Damage && e.target == 1) dealt += e.value
            if (e.kind == EventKind.Skill && e.source == 1) break
        }
        assertTrue(dealt >= 1000, "$dealt")
    }

    @Test
    fun `치명타와 변동은 범위 안`() {
        val hits =
            (1L..40L)
                .flatMap { fight(listOf(a), listOf(unit("e", Side.Enemy, attack = 0)), it).events }
                .filter { it.kind == EventKind.Damage && it.source == 0 }
        assertTrue(hits.all { it.value in 95..105 || it.value in 142..158 })
        assertTrue(hits.any { it.value > 105 })
    }

    @Test
    fun `원정대원은 능력치 절반`() {
        assertEquals(Stats(500, 50), a.asMember().stats)
    }
}
