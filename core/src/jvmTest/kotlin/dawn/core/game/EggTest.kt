package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun GameState.day(
    n: Long,
    tokens: Long = 200_000_000L,
) = settle(Tool.Claude to mapOf(TODAY + n to tokens), now = NOW + n * DAY_MILLIS)

class EggTest {
    @Test
    fun `알은 별빛 60 120 200에 부화하고 그 뒤로는 300마다 부화한다`() {
        assertEquals(listOf(60L, 120L, 200L, 500L, 800L), (1..5).map { nextEggAt(it) })
    }

    @Test
    fun `두 번째부터 네 번째 알은 아직 없는 계열이다`() {
        repeat(200) { seed ->
            val state = firstRun(seed.toLong()).day(0, 8_000_000L)

            assertEquals(4, state.hero(Tool.Claude).eggs)
            assertEquals(4, state.pets.size)
        }
    }

    @Test
    fun `전설 없이 20개가 지나면 다음은 전설이다`() {
        repeat(100) { seed ->
            var state = firstRun(seed.toLong())
            repeat(60) {
                state = state.day(it.toLong(), 500_000_000L)
                assertTrue(state.sinceLegendary <= 20, "seed $seed")
            }
        }
    }

    @Test
    fun `희귀도는 대략 70 25 5이고 1퍼센트는 색이 다르다`() {
        val pets = (0L until 3000L).map { seed -> firstRun(seed).day(0, 8_000_000L) }.flatMap { it.pets.values }
        val rarity = pets.groupingBy { pet -> content.species.first { it.key == pet.species }.rarity }.eachCount()
        val share = { r: Rarity -> 100.0 * rarity.getValue(r) / pets.size }

        assertTrue(share(Rarity.Common) in 66.0..74.0, share(Rarity.Common).toString())
        assertTrue(share(Rarity.Rare) in 22.0..29.0)
        assertTrue(share(Rarity.Legendary) in 3.5..6.5)
        assertTrue(100.0 * pets.count { it.shiny } / pets.size in 0.4..1.8)
        assertTrue(pets.map { it.female }.distinct().size == 2)
        assertTrue(pets.map { it.nature }.distinct().size == 20)
    }

    @Test
    fun `중복은 돌파 5단계까지 오르고 그 뒤는 골드가 된다`() {
        var state = firstRun()
        repeat(400) { state = state.day(it.toLong(), 500_000_000L) }

        assertEquals(content.species.size, state.pets.size)
        assertTrue(state.pets.values.all { it.breakthrough <= 5 })
        assertTrue(state.pets.values.any { it.breakthrough == 5 })
        assertTrue(state.gold > 0)
        val offered = state.pets.values.first { it.offeredNature != null }
        val taken = state.on(ChooseNature(offered.species, takeNew = true)).pets.getValue(offered.species)
        assertEquals(offered.offeredNature, taken.nature)
        assertEquals(null, taken.offeredNature)
    }

    @Test
    fun `다시 읽어 이어 해도 부화 결과가 같다`() {
        repeat(50) { seed ->
            val half = firstRun(seed.toLong()).day(0)
            val resumed = checkNotNull(decodeSave(encodeSave(half)))

            assertEquals(half.day(1), resumed.day(1))
        }
    }
}
