package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun plain(): GameState = firstRun().withTrait("담대함").let { it.withPet { pet -> pet.copy(nature = "조심성") } }

private fun GameState.withPet(change: (Pet) -> Pet): GameState {
    val key = hero(Tool.Claude).mainPet
    return copy(pets = pets + (key to change(pets.getValue(key))))
}

private fun GameState.mainPet() = pets.getValue(hero(Tool.Claude).mainPet)

private fun GameState.huntGold(hourOfDay: Int): Double {
    val from = copy(collectedAt = NOW + hourOfDay * HOUR)
    return from.collect(NOW + (hourOfDay + 1) * HOUR).gold
}

private fun GameState.fed() = settle(Tool.Claude to mapOf(TODAY to 200_000L)).mainPet().xpTenths

class TraitTest {
    @Test
    fun `모든 특성과 성격은 core가 처리하거나 전투 효과로 표시한다`() {
        assertEquals(content.traits.toSet(), GROWTH_TRAITS + BATTLE_TRAITS)
        assertEquals(content.natures.toSet(), GROWTH_NATURES + BATTLE_NATURES)
        assertEquals(emptySet(), GROWTH_TRAITS intersect BATTLE_TRAITS)
    }

    @Test
    fun `새벽과 밤의 특성은 그 시간 사냥 골드만 12퍼센트 올린다`() {
        val base = plain()
        val early = base.withTrait("새벽잠 없는 자")
        val night = base.withTrait("야행자")

        assertEquals(base.huntGold(5) * 1.12, early.huntGold(5), 1e-6)
        assertEquals(base.huntGold(9), early.huntGold(9), 1e-6)
        assertEquals(base.huntGold(0) * 1.12, night.huntGold(0), 1e-6)
        assertEquals(base.huntGold(5), night.huntGold(5), 1e-6)
    }

    @Test
    fun `느긋한 행군은 사냥 골드를 2퍼센트 올린다`() {
        val base = plain()

        assertEquals(base.huntGold(10) * 1.02, base.withTrait("느긋한 행군").huntGold(10), 1e-6)
    }

    @Test
    fun `수집가는 도감 10종마다 1퍼센트이고 최대 12퍼센트다`() {
        val base = plain()
        val many = base.copy(dex = (1..24).map { "beast$it" }.toSet())
        val full = base.copy(dex = (1..500).map { "beast$it" }.toSet())

        assertEquals(base.huntGold(10) * 1.02, many.withTrait("수집가").huntGold(10), 1e-6)
        assertEquals(base.huntGold(10) * 1.12, full.withTrait("수집가").huntGold(10), 1e-6)
    }

    @Test
    fun `행운 환수는 사냥 골드를 3퍼센트 올린다`() {
        val base = plain()

        assertEquals(base.huntGold(10) * 1.03, base.withPet { it.copy(nature = "행운") }.huntGold(10), 1e-6)
    }

    @Test
    fun `자애와 왕성함은 환수 경험치를 5퍼센트 올린다`() {
        val base = plain()

        assertEquals(320, base.fed())
        assertEquals(336, base.withTrait("자애").fed())
        assertEquals(336, base.withPet { it.copy(nature = "왕성함") }.fed())
    }

    @Test
    fun `길잡이의 별은 알에 드는 별빛을 8퍼센트 줄인다`() {
        val base = plain()
        val guided = base.withTrait("길잡이의 별")

        assertEquals(60, eggCost(base.hero(Tool.Claude)))
        assertEquals(56, eggCost(guided.hero(Tool.Claude)))
        assertEquals(1, base.settle(Tool.Claude to mapOf(TODAY to 640_000L)).hero(Tool.Claude).eggs)
        assertEquals(2, guided.settle(Tool.Claude to mapOf(TODAY to 640_000L)).hero(Tool.Claude).eggs)
    }

    @Test
    fun `탐구심과 별의 가호는 새 계열과 색이 다른 환수를 늘린다`() {
        val owned = content.species.filterIndexed { index, _ -> index % 2 == 0 }

        fun hatch(
            trait: String,
            seed: Long,
        ): GameState {
            val base = firstRun(seed).withTrait(trait)
            val pets = owned.associate { it.key to Pet(it.key, "용맹", true, false) }
            val ready = base.copy(pets = base.pets + pets)
            return ready
                .copy(heroes = ready.heroes.mapValues { it.value.copy(eggs = 4) })
                .settle(Tool.Claude to mapOf(TODAY to 500_000_000L))
        }

        fun total(trait: String) = (1L..300L).map { hatch(trait, it) }

        fun List<GameState>.families() = sumOf { it.pets.size }

        fun List<GameState>.shinies() = sumOf { s -> s.pets.values.count { it.shiny } }

        val none = total("담대함")
        val curious = total("탐구심")
        val blessed = total("별의 가호")
        assertTrue(curious.families() > none.families(), "${curious.families()} ${none.families()}")
        assertTrue(blessed.shinies() > none.shinies(), "${blessed.shinies()} ${none.shinies()}")
    }

    @Test
    fun `전리품 감별사는 돌파가 가득 찬 중복 골드를 30퍼센트 더 준다`() {
        fun spare(trait: String): Double {
            val base = firstRun().withTrait(trait)
            val pets = content.species.associate { it.key to Pet(it.key, "용맹", true, false, breakthrough = 5) }
            return base.copy(pets = pets).settle(Tool.Claude to mapOf(TODAY to 2_000_000L)).gold
        }

        assertTrue(spare("담대함") > 0)
        assertEquals(spare("담대함") * 1.3, spare("전리품 감별사"), 1e-6)
    }

    @Test
    fun `조건이 붙는 효과는 전투 키로 넘긴다`() {
        val state = plain().withTrait("불굴").withPet { it.copy(nature = "느림보") }
        val keeper = actorStats(state, Actor.Keeper(Tool.Claude, 100), content)
        val pet = actorStats(state, Actor.Summoned(state.hero(Tool.Claude).mainPet), content)

        assertEquals(listOf("trait:불굴"), keeper?.keys)
        assertEquals(listOf("trait:불굴", "nature:느림보"), pet?.keys)
    }
}
