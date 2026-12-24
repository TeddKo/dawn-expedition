package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val IDLE = 100_000

/** 문구대로 일어나는지 확인하는 작은 전투. */
class EffectTextTest {
    private fun dummy(
        id: String,
        side: Side = Side.Enemy,
        hp: Long = 1_000_000,
        attack: Long = 0,
        row: Row = Row.Front,
    ) = unit(id, side, hp = hp, attack = attack, row = row)

    /** 평타 없이 40틱에 [skills]를 쓰는 아군. */
    private fun caster(
        vararg skills: Skill,
        attack: Long = 100,
    ) = unit("c", Side.Ally, hp = 1_000_000, attack = attack, kind = UnitKind.Boss, skills = skills.toList())
        .copy(stats = Stats(1_000_000, attack, IDLE))

    private fun BattleResult.hits(source: Int) = events.filter { it.kind == EventKind.Damage && it.source == source }

    @Test
    fun `기술이 둘인 마물은 둘 다 쓴다`() {
        for (beast in content.beasts.values.filter { it.skills.size > 1 }) {
            val result = fight(listOf(content.beastUnit(beast.key, "b")), listOf(dummy("e")), 1)

            val used =
                result.events
                    .filter { it.kind == EventKind.Skill }
                    .map { it.value }
                    .toSet()

            assertEquals(setOf(0L, 1L), used, beast.key)
        }
    }

    @Test
    fun `끝날 때의 효과는 지속 시간이 지나고 일어난다`() {
        val cast = caster(skill("5초 동안 팀 피해 -28%, 끝날 때 적 모두에게 70% 피해", cooldown = IDLE))

        val result = fight(listOf(cast), listOf(dummy("e")), 1)

        assertEquals(listOf(90), result.hits(0).map { it.tick })
    }

    @Test
    fun `적 모두에게 되돌리는 피해는 때리지 않은 적에게도 간다`() {
        val cast = caster(skill("받은 피해의 25%를 적 모두에게", cooldown = IDLE))
        val foes = listOf(dummy("e", attack = 100), dummy("idle", row = Row.Back))

        val result = fight(listOf(cast), foes, 1)

        assertTrue(result.hits(0).any { it.target == 2 })
    }

    @Test
    fun `옆 적 모두는 남은 적을 모두 때린다`() {
        val cast = caster(skill("250% 피해와 옆 적 모두에게 70% 피해", cooldown = IDLE))

        val result = fight(listOf(cast), List(4) { dummy("e$it") }, 1)

        assertEquals(setOf(1, 2, 3, 4), result.hits(0).map { it.target }.toSet())
    }

    @Test
    fun `해골 병사는 앞줄의 타격을 대신 맞는다`() {
        val summon =
            content.jobs
                .getValue("warlock")
                .paths[1]
                .skill
        val cast = caster(summon.copy(cost = 0, cooldown = IDLE), attack = 0)
        val bare = caster(attack = 0)
        val foe = dummy("e", attack = 100)

        fun taken(ally: BattleUnit) = fight(listOf(ally), listOf(foe), 1).hits(1).count { it.tick in 41..140 }

        assertEquals(taken(bare) - 3, taken(cast))
    }

    @Test
    fun `보호막과 껍질 부수기 효과는 껍질에도 붙는다`() {
        val shell = skill("8초 동안 공격력이 낮은 타격은 껍질에 막혀 피해 -60%", cooldown = IDLE, foe = true)
        val foe = dummy("e").copy(kind = UnitKind.Boss, skills = listOf(shell))
        val plain = unit("a", Side.Ally, hp = 1_000_000, attack = 1000)
        val breaker = plain.copy(passives = listOf(Passive(PassiveKind.ShieldedFoe, 100)))

        fun after(ally: BattleUnit) = fight(listOf(ally), listOf(foe), 1).hits(0).first { it.tick > 40 }.value

        assertTrue(after(breaker) > after(plain) * 3 / 2)
    }

    @Test
    fun `보호막이 남아 있는 동안만 회복한다`() {
        val guard = skill("앞줄에 보호막 13%, 보호막이 남아 있으면 1초마다 0.5% 회복", cooldown = IDLE)
        val cast = caster(guard, attack = 0)
        val breaker = dummy("e", attack = 1_000_000 / 5)

        val result = fight(listOf(cast), listOf(breaker), 1)

        val broken = result.hits(1).first { it.tick > 40 && it.value > 1_000_000 * 13 / 100 }.tick
        assertTrue(result.events.none { it.kind == EventKind.Heal && it.tick > broken })
    }

    @Test
    fun `선봉 환수는 앞줄에 서서 공격이 오른다`() {
        val archer = unit("a", Side.Ally, row = Row.Back)

        val van = listOf(archer).withTraits(emptyList(), mapOf("a" to content.natures.getValue("선봉"))).single()

        assertEquals(Row.Front, van.row)
        val foe = dummy("e")
        val plain = fight(listOf(archer), listOf(foe), 1).hits(0).first().value
        assertTrue(fight(listOf(van), listOf(foe), 1).hits(0).first().value > plain)
    }
}
