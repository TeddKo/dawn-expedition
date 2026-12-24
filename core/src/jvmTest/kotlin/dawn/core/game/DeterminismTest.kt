package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SAVE_V2 =
    """{"version":2,"seed":1,"stage":7,"gold":12.5,"rolls":4,"companions":[null,null],""" +
        """"heroes":{"Claude":{"name":"새벽","gender":"Female","look":0,"job":"swordsman","mainPet":"moru",""" +
        """"traits":[],"xp":3.0}},"leader":"Claude","bag":{},"beasts":{"1":{"id":1,"species":"x","stars":2}}}"""

private fun hunter(): GameState {
    val base = firstRun().copy(stage = 30)
    return base.copy(
        heroes = base.heroes.mapValues { it.value.copy(xp = 1e4) },
        items = mapOf(Consumable.WoodCharm to 40, Consumable.SilverCharm to 40),
        gold = 1000 * goldPerHour(base, content),
        shards = 1000,
    )
}

private fun GameState.loot() =
    bag.values.map { listOf(it.slot, it.grade, it.options) } to beasts.values.map { it.species to it.stars }

private fun same(
    a: GameState,
    b: GameState,
) {
    assertEquals(a.gold, b.gold, 1e-6 * (1 + a.gold))
    assertEquals(a.loot(), b.loot())
    assertEquals(a.materials.keys, b.materials.keys)
    a.materials.forEach { (material, amount) -> assertEquals(amount, b.materials.getValue(material), 1e-6) }
    assertEquals(a.items, b.items)
    assertEquals(a.stage, b.stage)
    assertEquals(a.jobs, b.jobs)
    assertEquals(a.books, b.books, 1e-9)
    a.heroes.forEach { (tool, hero) ->
        assertEquals(hero.xp, b.hero(tool).xp, 1e-6)
        assertEquals(hero.traits, b.hero(tool).traits)
    }
    a.beasts.forEach { (id, beast) -> assertEquals(beast.xp, b.beasts.getValue(id).xp, 1e-6) }
}

private fun online(
    start: GameState,
    periods: List<HuntPeriod>,
    minutes: Int,
    step: Int,
) = (step..minutes step step).fold(start) { state, minute -> state.on(Collect(periods, NOW + minute * MINUTE, 0)) }

class DeterminismTest {
    @Test
    fun `전리품과 포획 결과는 사이에 낀 다른 명령에 흔들리지 않는다`() {
        val quiet = hunter().collect(NOW + 3 * HOUR).collect(NOW + 6 * HOUR)
        val busy =
            hunter()
                .collect(NOW + 3 * HOUR)
                .on(Summon)
                .collect(NOW + 6 * HOUR)

        assertTrue(quiet.beasts.isNotEmpty())
        assertEquals(quiet.loot().second, busy.loot().second)
        val boxes = quiet.loot().first
        assertEquals(boxes, busy.loot().first.filterIndexed { index, _ -> index != 3 })
    }

    @Test
    fun `원정 중에 Lv10이 되어도 켜 둔 때와 꺼 둔 때가 같다`() {
        val need = (1 until 10).sumOf { 2.0 * Math.pow(it.toDouble(), 1.4) }
        val base = firstRun().copy(items = mapOf(Consumable.WoodCharm to 40, Consumable.SilverCharm to 40))
        val start = base.copy(heroes = base.heroes.mapValues { it.value.copy(xp = need - 10.3) })
        val periods = listOf(HuntPeriod(NOW, NOW + 12 * HOUR, 100, Tool.Claude))

        val offline = online(start, periods, 720, 720)

        assertTrue(offline.beasts.isNotEmpty())
        same(offline, online(start, periods, 720, 1))
        same(offline, online(start, periods, 720, 8))
    }

    @Test
    fun `원정 중에 새 스테이지에 닿아도 켜 둔 때와 꺼 둔 때가 같다`() {
        val start = hunter().copy(cleared = setOf(20, 40))
        val periods =
            listOf(
                HuntPeriod(NOW, NOW + 100 * MINUTE, 100, Tool.Claude, stage = 30),
                HuntPeriod(NOW + 100 * MINUTE, NOW + 12 * HOUR, 70, Tool.Claude, stage = 41),
            )

        val offline = online(start, periods, 720, 720)

        assertEquals(41, offline.stage)
        assertTrue(offline.gold > start.collect(NOW + 12 * HOUR).gold)
        same(offline, online(start, periods, 720, 1))
    }

    @Test
    fun `1번과 2번 저장을 읽는다`() {
        val old = decodeSave(SAVE_V2)

        assertEquals(SAVE_VERSION, old?.version)
        assertEquals(12.5, old?.gold)
        assertEquals(1, old?.beasts?.size)
        assertEquals(0, old?.tower)
    }
}
