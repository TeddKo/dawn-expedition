package dawn.core.game

import dawn.core.usage.Tool
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SAVE_V1 =
    """{"version":1,"seed":1,"stage":7,"gold":12.5,"companions":[null,null],""" +
        """"heroes":{"Claude":{"name":"새벽","gender":"Female","look":0,"job":"swordsman","mainPet":"moru",""" +
        """"traits":[],"xp":3.0}},"leader":"Claude","seen":{"Claude":{"20000":5}}}"""

private fun allBuilt(level: Int = 10) = Facility.entries.associateWith { level }

private fun rich(seed: Long): GameState {
    val base = firstRun(seed).copy(stage = 200)
    return base.copy(
        gold = 400 * goldPerHour(base, content),
        stones = 500,
        facilities = allBuilt(),
        materials = Material.entries.associateWith { 100.0 },
        heroes = base.heroes.mapValues { it.value.copy(xp = 1e5) },
    )
}

private fun GameState.liquidation(): Double {
    val trade = content.economy.trade
    val gear =
        bag.values
            .filter { it.grade != Grade.Mythic }
            .sumOf { it.worth * trade.sellRate * (1 + trade.marketBonus) }
    val stock = materials.values.sum() * 0.01 * 1.3 * goldPerHour(this, content)
    return gold + gear + stock
}

private fun GameState.randomTrade(random: Random): GameCommand {
    val now = NOW + random.nextLong(30) * DAY_MILLIS
    val id = bag.keys.randomOrNull(random) ?: 0
    val sameGrade =
        bag.values
            .groupBy { it.grade }
            .values
            .filter { it.size >= 3 }
            .randomOrNull(random)
    return when (random.nextInt(14)) {
        0 -> {
            BuyGear(shopOffers(this, now, content).randomOrNull(random)?.id.orEmpty(), now)
        }

        1 -> {
            Sell(id)
        }

        2 -> {
            BuyBack(sold.randomOrNull(random)?.gear?.id ?: 0)
        }

        3 -> {
            Melt(id)
        }

        4 -> {
            Combine(
                sameGrade
                    ?.shuffled(random)
                    ?.take(3)
                    ?.map { it.id }
                    .orEmpty(),
            )
        }

        5 -> {
            Enhance(Tool.Claude, Slot.entries.random(random))
        }

        6 -> {
            Reforge(id, 0)
        }

        7 -> {
            ChooseReforge(id, random.nextBoolean())
        }

        8 -> {
            CraftItem(Consumable.entries.random(random), random.nextInt(1, 4))
        }

        9 -> {
            BuyItem(Consumable.entries.random(random))
        }

        10 -> {
            SellMaterial(Material.entries.random(random), random.nextInt(1, 20), now)
        }

        11 -> {
            Equip(Tool.Claude, id)
        }

        12 -> {
            GetWorkTool("낚시", random.nextInt(1, 4), random.nextBoolean())
        }

        else -> {
            RefineStones(random.nextInt(1, 4))
        }
    }
}

class EconomyTest {
    @Test
    fun `사고 팔고 강화하고 분해하고 만드는 순서를 어떻게 섞어도 골드가 늘지 않는다`() {
        repeat(200) { seed ->
            val random = Random(seed)
            var state = rich(seed.toLong())
            val trader = seed % 2 == 0
            if (trader) state = state.copy(jobs = mapOf("시장 장사" to 1))
            var limit = state.liquidation()
            repeat(300) {
                val command = state.randomTrade(random)
                state = state.on(command)
                assertTrue(state.liquidation() <= limit * (1 + 1e-12), "seed $seed $command")
                if (trader) limit = state.liquidation()
            }
        }
    }

    @Test
    fun `장비를 사고 착용하고 강화한다`() {
        var state = rich(3)
        state = state.on(BuyGear(shopOffers(state, NOW, content).first().id, NOW))
        val gear = state.bag.values.single()
        state = state.on(Equip(Tool.Claude, gear.id))
        repeat(12) { state = state.on(Enhance(Tool.Claude, gear.slot)) }

        assertTrue((state.hero(Tool.Claude).enhance[gear.slot] ?: 0) >= 10)
        assertEquals(state, state.on(Sell(gear.id)))
    }

    @Test
    fun `소환은 별조각 100개를 쓰고 40번 안에 전설이 나온다`() {
        var state = firstRun().copy(shards = 4100)
        repeat(41) { state = state.on(Summon) }

        assertEquals(0, state.shards)
        assertTrue(state.bag.values.any { it.grade >= Grade.Legendary })
    }

    @Test
    fun `합성은 셋을 한 단계 높은 하나로 바꾸고 영웅은 합성하지 않는다`() {
        fun gear(
            id: Int,
            grade: Grade,
        ) = Gear(id, Slot.Ring, grade, 0, 1.0)
        val commons = rich(1).copy(nextId = 10, bag = (1..3).associateWith { gear(it, Grade.Common) })
        val epics = rich(1).copy(nextId = 10, bag = (1..3).associateWith { gear(it, Grade.Epic) })

        assertEquals(
            listOf(Grade.Rare),
            commons
                .on(Combine(listOf(1, 2, 3)))
                .bag.values
                .map { it.grade },
        )
        assertEquals(epics, epics.on(Combine(listOf(1, 2, 3))))
    }

    @Test
    fun `일터 수입은 켠 동안과 꺼진 동안이 같고 현지 시간대를 따른다`() {
        repeat(20) { seed ->
            var start = rich(seed.toLong())
            val beasts = content.beasts.take(10).mapIndexed { i, it -> Beast(i + 1, it.key, 1 + i % 5) }
            start = start.copy(beasts = beasts.associateBy { it.id }, nextId = 100, gold = 0.0)
            val periods = listOf(HuntPeriod(NOW, NOW + 6 * HOUR, 50, Tool.Claude))
            val zone = 9 * HOUR + 30 * MINUTE
            val offline = start.on(Collect(periods, NOW + 10 * HOUR, zone))
            var online = start
            (1..120).forEach { online = online.on(Collect(periods, NOW + it * 5 * MINUTE, zone)) }

            assertTrue(offline.gold > 0)
            assertEquals(offline.gold, online.gold, offline.gold * 1e-9)
            Material.entries.forEach {
                assertEquals(offline.materials[it] ?: 0.0, online.materials[it] ?: 0.0, 1e-6)
            }
            assertEquals(offline.books, online.books, 1e-6)
            beasts.forEach {
                assertEquals(offline.beasts.getValue(it.id).xp, online.beasts.getValue(it.id).xp, 1e-6)
            }
        }
    }

    @Test
    fun `마을을 다 지어도 일터 수입은 사냥의 60퍼센트를 넘지 않는다`() {
        val beasts = content.beasts.mapIndexed { i, it -> Beast(i + 1, it.key, 3) }
        val start = rich(1).copy(beasts = beasts.associateBy { it.id }, gold = 0.0)
        var state = start
        repeat(60) { day ->
            repeat(2) {
                val now = NOW + day * DAY_MILLIS + (it + 1) * 12 * HOUR
                state = state.on(Collect(emptyList(), now, 0))
            }
        }

        assertTrue(
            state.gold <= 0.6 * goldPerHour(start, content) * 24 * 60,
            "${state.gold / goldPerHour(start, content) / 60}",
        )
    }

    @Test
    fun `일은 하나에 한 마리이고 고정한 마물은 옮기지 않는다`() {
        val beasts = content.beasts.take(12).mapIndexed { i, it -> Beast(i + 1, it.key, 3) }
        val state = rich(1).copy(beasts = beasts.associateBy { it.id }).on(AssignJob(12, "구걸"))
        val placed = placeWorkers(state, Situation("밤", "비", "평범한 날"), content)

        assertEquals(8, placed.size)
        assertEquals(8, placed.values.toSet().size)
        assertEquals(12, placed["구걸"])
    }

    @Test
    fun `원정대장 10레벨부터 사냥 시간마다 마주치고 부적으로 포획한다`() {
        val young = firstRun().collect(NOW + 12 * HOUR)
        val state = rich(1).copy(items = mapOf(Consumable.WoodCharm to 100)).collect(NOW + 12 * HOUR)

        assertEquals(0, young.encounters)
        assertEquals(12, young.bag.size)
        assertEquals(88, state.items[Consumable.WoodCharm])
        assertTrue(state.beasts.isNotEmpty())
        assertTrue(state.beasts.values.all { beastLevel(state, it, content) <= partyLevel(state, content) })
        assertEquals(12, rich(1).collect(NOW + 12 * HOUR).encounters)
    }

    @Test
    fun `같은 종 다섯을 놓아주면 남은 한 마리의 자질이 오른다`() {
        val beasts = (1..6).associateWith { Beast(it, content.beasts.first().key, 1) }
        val state = rich(1).copy(beasts = beasts).on(Release(1, (2..6).toList()))

        assertEquals(listOf(2), state.beasts.values.map { it.stars })
    }

    @Test
    fun `놓아줄 마물은 잠금, 동료, 지정 일꾼, 도구 든 것, 자질이 높은 것을 빼고 낮은 자질부터 고른다`() {
        val species = content.beasts.first().key
        val spare = (2..6).associateWith { Beast(it, species, 1) }
        val kept =
            listOf(
                Beast(1, species, 2),
                Beast(7, species, 1, locked = true),
                Beast(8, species, 1),
                Beast(9, species, 1),
                Beast(10, species, 1, tool = "광산/1"),
                Beast(11, species, 3),
                Beast(12, "other", 1),
            ).associateBy { it.id }
        val state =
            rich(1).copy(beasts = kept + spare, companions = listOf(beastRef(8)), pinnedJobs = mapOf("광산" to 9))

        assertEquals(listOf(2, 3, 4, 5, 6), releaseOthers(state, 1))
        assertEquals(emptyList(), releaseOthers(state.copy(beasts = state.beasts - 6), 1))
        assertEquals(
            listOf(3),
            state
                .on(Release(1, releaseOthers(state, 1)))
                .beasts[1]
                ?.stars
                .let(::listOfNotNull),
        )
    }

    @Test
    fun `자동 배분은 남겨 둘 골드를 지키고 비율대로 쓴다`() {
        val start = rich(1).copy(facilities = emptyMap())
        val reserve = start.gold / 2
        val state = start.on(SetSpending(emptyMap(), reserve)).on(AutoSpend)

        assertTrue(state.gold >= reserve - 1e-6)
        assertTrue(state.training > 0)
        assertTrue(facilityLevels(state) > 0)
        assertTrue((state.items[Consumable.WoodCharm] ?: 0) > 0)
        assertTrue(state.purses.values.sum() <= state.gold - reserve + 1e-6)
        assertEquals(state, state.on(AutoSpend))
    }

    @Test
    fun `시설은 난이도를 따라 열리고 마을을 다 지어야 등대가 열린다`() {
        val early = rich(1).copy(stage = 1, facilities = allBuilt(1), gold = 1e30)
        val done = rich(1).copy(stage = 421, gold = 1e30)

        assertNull(facilityCost(early, Facility.Mine, content))
        assertNull(lighthouseCost(early, content))
        assertNotNull(lighthouseCost(done, content))
        assertEquals(1, done.on(OfferLighthouse).lighthouse)
    }

    @Test
    fun `자동 정리는 더 좋은 장비를 입히고 전설과 잠근 장비를 남긴다`() {
        fun gear(
            id: Int,
            grade: Grade,
            locked: Boolean = false,
        ) = Gear(id, Slot.Ring, grade, 0, 100.0, locked = locked)
        val bag =
            listOf(gear(1, Grade.Common), gear(2, Grade.Epic), gear(3, Grade.Common, true), gear(4, Grade.Legendary))
        val state = rich(1).copy(bag = bag.associateBy { it.id }, nextId = 5).on(Tidy(NOW))

        assertEquals(4, state.hero(Tool.Claude).gear[Slot.Ring])
        assertEquals(setOf(3, 4), state.bag.keys)
    }

    @Test
    fun `능력치는 장비와 단련과 출전 비율을 반영한다`() {
        val base = rich(1)
        val grown = base.copy(training = 100, bag = mapOf(1 to Gear(1, Slot.Weapon, Grade.Epic, 0, 0.0)))
        val worn = grown.on(Equip(Tool.Claude, 1))

        fun attack(
            state: GameState,
            power: Int = 100,
        ) = assertNotNull(actorStats(state, Actor.Keeper(Tool.Claude, power), content)).attack

        assertEquals(attack(base) * 1.52 * 1.04, attack(worn), 1e-6)
        assertEquals(attack(worn) / 2, attack(worn, 50), 1e-6)
        assertNotNull(actorStats(base, Actor.Summoned(base.hero(Tool.Claude).mainPet), content))
        assertNull(actorStats(base, Actor.Captured(99), content))
    }

    @Test
    fun `1번 저장을 읽고 저장은 왕복해도 같다`() {
        val old = assertNotNull(decodeSave(SAVE_V1))
        val state = rich(1).collect(NOW + 12 * HOUR).on(AutoSpend).on(Tidy(NOW))

        assertEquals(SAVE_VERSION, old.version)
        assertEquals(12.5, old.gold)
        assertTrue(old.bag.isEmpty())
        assertEquals(state, decodeSave(encodeSave(state)))
    }
}
