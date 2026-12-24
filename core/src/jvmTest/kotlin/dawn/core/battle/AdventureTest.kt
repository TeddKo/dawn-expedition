package dawn.core.battle

import dawn.core.game.Dungeon
import dawn.core.world.Land
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AdventureTest {
    private val party =
        listOf(
            content.heroUnit("priest", 1, "h"),
            content.petUnit("moru", 3, "a"),
            content.petUnit("kkamu", 3, "b"),
            content.petUnit("rami", 3, "c"),
        )
    private val grown = party.map { it.scaled(enemyScale(LAST_STAGE) * 2 / 10_000) }

    @Test
    fun `보통부터 중간보스는 국면이 더해짐`() {
        for (step in 10..110 step 20) {
            val easy = content.stageEnemies(step, 1, 0).single()
            val normal = content.stageEnemies(120 + step, 1, 0).single()
            assertTrue(easy.skills.none { it.below > 0 })
            assertTrue(normal.skills.any { it.below == 50 }, normal.id)
        }
    }

    @Test
    fun `탑의 시련`() {
        assertEquals(emptyList(), content.towerFloor(5, party, 1).trials)
        assertEquals(50, content.towerFloor(15, party, 1).rules.allyHealPercent)
        assertEquals(
            party.map { it.role }.sorted(),
            content
                .towerFloor(25, party, 1)
                .enemies
                .map { it.role }
                .sorted(),
        )
        val storm = content.towerFloor(35, party, 1)
        assertTrue(storm.allies.filter { it.kind == UnitKind.Pet }.count { it.skills.isNotEmpty() } < 3)
        assertTrue(
            content
                .towerFloor(45, party, 1)
                .allies
                .first()
                .skills
                .isEmpty(),
        )
        assertEquals(1, content.towerFloor(55, party, 1).enemies.size)
        assertEquals(300, content.towerFloor(65, party, 1).rules.timeLimit)
        assertTrue(content.towerFloor(75, party, 1).rules.enemyRevive)
        assertEquals(2, content.towerFloor(85, party, 1).trials.size)
        assertEquals(
            "첫 원정대장의 잔상",
            content
                .towerFloor(100, party, 1)
                .enemies
                .single()
                .id,
        )
    }

    @Test
    fun `다 자란 편성은 탑 100층과 밤의 왕좌를 끝까지 통과`() {
        for (floor in 1..100) {
            val result = content.towerFloor(floor, grown, 7).fight(floor.toLong())
            assertEquals(Side.Ally, result.winner, "${floor}층 ${result.reason}")
        }
        for (difficulty in 0..3) {
            for (gate in 0..2) {
                val result = fight(grown, content.belmor(difficulty, gate, 7), 7)
                assertEquals(Side.Ally, result.winner, "$difficulty $gate ${result.reason}")
            }
        }
    }

    @Test
    fun `옛 원정대는 지역 보스 셋의 특징을 빌림`() {
        val names = content.landBosses.flatMap { it.borrowable }.map { it.name }
        assertEquals(
            3,
            content
                .belmor(0, 1, 5)
                .single()
                .skills
                .count { it.name in names },
        )
    }

    @Test
    fun `던전과 심연`() {
        for (dungeon in Dungeon.entries) {
            for (level in 0..3) assertEquals(1, content.dungeonEnemies(dungeon.ordinal, level).size)
        }
        val shallow = content.abyssEnemies(1, 3)
        val deep = content.abyssEnemies(50, 3)
        val abyssal = content.abyssEnemies(2_000, 3)
        assertTrue(
            abyssal.all { it.stats.hp >= deep.first().stats.hp && it.stats.attack > 0 },
            "${abyssal.first().stats}",
        )
        assertTrue(deep.sumOf { it.stats.hp } > shallow.sumOf { it.stats.hp })
        assertEquals(UnitKind.Boss, content.abyssEnemies(10, 3).single().kind)
    }

    @Test
    fun `미궁은 체력과 신성력을 다음 칸으로 넘김`() {
        val run = content.labyrinth(grown, 0, 11)
        assertEquals(12, run.rooms.size)
        assertEquals(RoomKind.Boss, run.rooms.last().kind)
        assertEquals(3, run.rooms.count { it.offer.size == 3 })
        assertTrue(run.cleared)
        val weak = content.labyrinth(party.map { it.scaled(100) }, 0, 11)
        assertTrue(!weak.cleared && weak.rooms.size <= 12)
        assertEquals(run, content.labyrinth(grown, 0, 11))
        val tight = content.labyrinth(party.map { it.scaled(300) }, 0, 11)
        assertTrue(tight.rooms.any { room -> room.vitals.values.any { it.hp < 10_000 } })
    }

    @Test
    fun `직접 쓴 땅과 만든 땅의 보스`() {
        fun land(
            id: String,
            mid: String,
            boss: String,
        ) = Land(id, null, 1, "땅", "바다", "scene", "세력", mid, boss, emptyList(), 100)

        val written = land("salt-coast", "소금게 군주 두르간", "조수를 삼킨 자 넬리아")
        assertEquals("소금게 군주 두르간", content.landEnemies(written, 10, 1).single().id)
        val made = land("gen-1", "가", "나")
        val boss = content.landEnemies(made, 20, 1).single()
        assertEquals(4, boss.skills.size)
        assertEquals(1, boss.skills.count { it.below == 50 })
        assertEquals(
            3,
            content
                .landEnemies(made, 10, 1)
                .single()
                .skills.size,
        )
        assertEquals(boss, content.landEnemies(made, 20, 1).single())
        assertEquals(3, content.landEnemies(made, 3, 1).size)
    }
}
