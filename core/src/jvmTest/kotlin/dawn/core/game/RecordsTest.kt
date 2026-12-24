package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ONE_TIME_SHARDS = 8_300
private const val BOSS_SHARDS = 6 * 100 + 6 * 300
private const val TOWER_SHARDS = 10 * 200

private fun complete() =
    firstRun().let { state ->
        state.copy(
            cleared = (10..480 step 10).toSet(),
            thrones = 4,
            tower = 100,
            pets = content.species.associate { it.key to Pet(it.key, "용맹", false, false) },
            dex = content.beasts.map { it.key }.toSet(),
            facilities = Facility.entries.associateWith { 10 },
            labyrinthRuns = 10,
            abyss = 10,
            clearedLands = setOf("a"),
            heroes = state.heroes.mapValues { it.value.copy(xp = 1e9) },
            stage = 480,
            beasts = mapOf(1 to Beast(1, content.beasts.first().key, 3)),
            bag = mapOf(1 to Gear(1, Slot.Weapon, Grade.Legendary, 0, 0.0)),
        )
    }

class RecordsTest {
    @Test
    fun `한 번만 받는 별조각은 모두 8300개다`() {
        val start = complete()
        val claimed = start.on(ClaimRecords)

        assertEquals(ONE_TIME_SHARDS, claimed.shards - start.shards + BOSS_SHARDS + TOWER_SHARDS)
        assertEquals(claimed, claimed.on(ClaimRecords))
        assertTrue(Achievement.entries.all { it.name in titles(claimed) })
    }

    @Test
    fun `처음 상태에는 받을 업적이 없다`() {
        val state = firstRun()

        assertEquals(state, state.on(ClaimRecords))
        assertEquals(emptyList(), titles(state))
    }

    @Test
    fun `마을 사업의 효과는 종류마다 20퍼센트를 넘지 않고 조금씩 는다`() {
        val state = firstRun()
        val few = state.copy(projects = 4)
        val many = state.copy(projects = 4_000)

        for (kind in ProjectKind.entries) {
            assertEquals(0.0, projectBonus(state, kind))
            assertTrue(projectBonus(many, kind) > projectBonus(few, kind))
            assertTrue(projectBonus(many, kind) <= 0.2)
        }
        assertTrue(projectBonus(few, ProjectKind.Work) > 0)
    }

    @Test
    fun `새 땅은 차례로 깨고 별조각 없이 골드와 장비를 준다`() {
        val start = firstRun()
        var state = start
        for (step in 1..20) state = state.on(LandStepCleared("숲", step))

        assertEquals(setOf("숲"), state.clearedLands)
        assertEquals(0, state.landStep)
        assertEquals(start.shards, state.shards)
        assertTrue(state.gold > start.gold && state.bag.size == 2)
        assertEquals(state, state.on(LandStepCleared("숲", 1)))
        assertEquals(start, start.on(LandStepCleared("숲", 2)))
    }

    @Test
    fun `심연은 지옥을 끝낸 뒤에 한 층씩 내려간다`() {
        val start = firstRun()
        assertEquals(start, start.on(AbyssCleared(1)))

        var state = start.copy(thrones = 4)
        assertEquals(state, state.on(AbyssCleared(2)))
        for (depth in 1..5) state = state.on(AbyssCleared(depth))

        assertEquals(5, state.abyss)
        assertEquals(1, state.bag.size)
    }

    @Test
    fun `숨겨진 방은 탑 층마다 한 번 열리고 스킬 책을 준다`() {
        val start = firstRun().copy(stage = 100, tower = 16)
        val found = start.on(TowerCleared(17, hidden = true))

        assertEquals(setOf(17), found.hiddenRooms)
        assertEquals(start.books + 1, found.books)
    }

    @Test
    fun `다시 잡은 새 땅 보스는 도전권을 쓰고 횟수를 남긴다`() {
        val start = firstRun().copy(clearedLands = setOf("숲"), tickets = 2)
        val won = start.on(LandRematch("숲", true))

        assertEquals(1, won.tickets)
        assertEquals(mapOf("숲" to 1), won.rematches)
        assertEquals(start, start.on(LandRematch("없는 땅", true)))
        assertEquals(start.heroes.keys, setOf(Tool.Claude))
    }
}
