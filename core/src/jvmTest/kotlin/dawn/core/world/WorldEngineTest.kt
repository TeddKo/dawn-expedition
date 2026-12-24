package dawn.core.world

import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val content =
    parseWorldContent(
        File("../assets/world/lands.json").readText(),
        File("../assets/world/parts.json").readText(),
    )

private val written =
    listOf("salt-coast", "bell-steppe", "glass-orchard", "blind-lighthouse", "root-city", "late-winter")

private fun WorldState.current() = lands.lastOrNull { !it.closed }

private fun WorldProgress.clear(land: Land) = copy(clearedLands = clearedLands + land.id)

private fun WorldProgress.grow() =
    copy(
        species = minOf(species + 1, MAX_SPECIES),
        facilityLevels = minOf(facilityLevels + 1, MAX_FACILITY_LEVELS),
        towerFloors = minOf(towerFloors + 2, MAX_TOWER_FLOORS),
        rematches = clearedLands.associateWith { (rematches[it] ?: 0) + 1 },
        days = days + 1,
    )

private fun Rumor.land() =
    (
        if (from ==
            null
        ) {
            content.start
        } else {
            content.lands[from]?.rumors
        }
    )?.getOrNull(id.substringAfterLast('-').toInt())?.land

private fun play(
    seed: Long,
    steps: Int,
    start: WorldProgress = WorldProgress(),
    pick: (WorldState) -> Unit = {},
): WorldState = playWithProgress(seed, steps, start, pick).first

private fun playWithProgress(
    seed: Long,
    steps: Int,
    start: WorldProgress = WorldProgress(),
    pick: (WorldState) -> Unit = {},
): Pair<WorldState, WorldProgress> {
    var progress = start
    var state = startWorld(seed, content, progress)
    repeat(steps) {
        progress = progress.grow()
        state = advanceWorld(state, progress, content, stage = it)
        pick(state)
        state.current()?.let { land -> progress = progress.clear(land) }
    }
    return state to progress
}

/** 기록에서 빠진 땅까지 처음 열린 순서대로 모은 것. */
private fun history(
    seed: Long,
    steps: Int,
    start: WorldProgress = WorldProgress(),
    pick: (WorldState) -> Unit = {},
): List<Land> {
    val all = linkedMapOf<String, Land>()
    play(seed, steps, start) { state ->
        state.lands.forEach { all.getOrPut(it.id) { it } }
        pick(state)
    }
    return all.values.toList()
}

private fun openLand(
    id: String,
    parent: String? = null,
) = Land(id, parent, 1, id, "숲", "", "", "", "", emptyList(), 1)

private fun clearRumor(n: Int) = Rumor("land-$n-0", "land-$n", "끝 $n", Trigger(TriggerKind.LandCleared))

private fun dayRumor(n: Int) = Rumor("land-$n-1", "land-$n", "날 $n", Trigger(TriggerKind.DaysTogether, 100))

private fun trimmed(
    rumors: List<Rumor>,
    world: WorldContent = content.copy(start = emptyList()),
) = advanceWorld(WorldState(1, rumors = rumors), WorldProgress(), world, 1, autoOpen = false)

class WorldEngineTest {
    @Test
    fun `시작하면 소문 셋이 순서대로 생긴다`() {
        val state = startWorld(1, content, WorldProgress(days = 5, species = 2, facilityLevels = 9))
        assertEquals(
            listOf(TriggerKind.DaysTogether, TriggerKind.SpeciesCaught, TriggerKind.FacilityLevels),
            state.rumors.map { it.trigger.kind },
        )
        assertEquals(listOf("salt-coast", "bell-steppe", "glass-orchard"), state.rumors.map { it.land() })
        assertEquals(listOf(5, 2, 9), state.rumors.map { it.baseline })
        assertTrue(state.lands.isEmpty())
    }

    @Test
    fun `조건은 소문이 생긴 뒤 늘어난 양으로 센다`() {
        val base = WorldProgress(species = 40, days = 100)
        val start = startWorld(1, content, base)
        assertEquals(start, advanceWorld(start, base, content, 1))
        val two = advanceWorld(start, base.copy(species = 42), content, 1)
        assertEquals(start, two)
        val three = advanceWorld(start, base.copy(species = 43), content, 7)
        assertEquals(listOf("bell-steppe"), three.lands.map { it.id })
        assertEquals(7, three.lands.single().stage)
    }

    @Test
    fun `같은 입력으로 다시 불러도 그대로고 땅은 한 번에 하나만 열린다`() {
        val progress = WorldProgress(days = 1, species = 3, facilityLevels = 2)
        val once = advanceWorld(startWorld(1, content, WorldProgress()), progress, content, 1)
        assertEquals(once, advanceWorld(once, progress, content, 1))
        assertEquals(listOf("salt-coast"), once.lands.map { it.id })
        assertEquals(listOf("start-1", "start-2"), once.ready)
        val cleared = progress.clear(once.lands.single())
        val next = advanceWorld(once, cleared, content, 2)
        assertEquals(next, advanceWorld(next, cleared, content, 2))
        assertEquals(listOf("salt-coast", "bell-steppe"), next.lands.map { it.id })
    }

    @Test
    fun `땅이 끝난 순간의 진행도가 새 소문의 기준이 된다`() {
        val first = advanceWorld(startWorld(1, content, WorldProgress()), WorldProgress(days = 1), content, 1)
        val end = WorldProgress(days = 1, species = 2).clear(first.lands.single())
        val state = advanceWorld(first, end, content, 2)
        val species = state.rumors.single { it.from == "salt-coast" && it.trigger.kind == TriggerKind.SpeciesCaught }
        assertEquals(2, species.baseline)
        assertEquals("blind-lighthouse", state.current()?.id)
        assertEquals("salt-coast", state.current()?.parent)
    }

    @Test
    fun `기다리는 소문을 직접 고른다`() {
        val start = startWorld(1, content, WorldProgress())
        assertEquals(start, openRumor(start, "start-0", content, 1))
        val waiting = start.copy(ready = listOf("start-0", "start-2"))
        val chosen = openRumor(waiting, "start-2", content, 3)
        assertEquals("glass-orchard", chosen.lands.single().id)
        assertEquals(listOf("start-0"), chosen.ready)
        assertEquals(chosen, openRumor(chosen, "start-0", content, 3))
        assertEquals(waiting, openRumor(waiting, "start-1", content, 3))
    }

    @Test
    fun `직접 쓴 여섯 땅이 데이터대로 이어지고 그 뒤는 만든 땅이 된다`() {
        val lands = history(seed = 3, steps = 40)
        val byId = lands.associateBy { it.id }
        assertTrue(byId.keys.containsAll(written))
        assertNull(byId.getValue("salt-coast").parent)
        assertEquals("salt-coast", byId.getValue("blind-lighthouse").parent)
        assertEquals("bell-steppe", byId.getValue("root-city").parent)
        assertEquals("glass-orchard", byId.getValue("late-winter").parent)
        assertEquals(2, byId.getValue("root-city").depth)
        val generated = lands.filter { it.id !in written }
        assertTrue(generated.any { it.parent == "blind-lighthouse" })
    }

    @Test
    fun `같은 시드는 같은 세계이고 다른 시드는 다른 세계다`() {
        assertEquals(play(11, 50), play(11, 50))
        assertNotEquals(play(11, 50).lands, play(12, 50).lands)
    }

    @Test
    fun `오래 이어 열어도 이름이 겹치지 않고 길이 끊기지 않는다`() {
        for (seed in 1L..20L) {
            var step = 0
            var last = WorldState(seed)
            val lands =
                history(seed, 300) {
                    last = it
                    step++
                    assertTrue(step < 2 || it.current() != null, "seed $seed step $step")
                    assertTrue(it.rumors.size <= MAX_RUMORS, "seed $seed step $step")
                    assertTrue(it.ready.all { id -> it.rumors.any { r -> r.id == id } })
                }
            val state = last
            assertEquals(300, lands.size)
            assertTrue(state.legends.isNotEmpty())
            val names = lands.map { it.name }
            val bosses = lands.flatMap { listOf(it.boss, it.midBoss) }
            assertEquals(names.size, names.toSet().size)
            assertEquals(bosses.size, bosses.toSet().size)
            val texts = names + bosses + lands.flatMap { it.story } + state.rumors.map { it.hint } + state.legends
            assertTrue(texts.none { '{' in it || '}' in it }, "seed $seed")
            lands.zipWithNext().filter { (_, b) -> b.id !in written }.forEach { (a, b) ->
                assertNotEquals(a.biome, b.biome)
                assertNotEquals(a.event, b.event)
                assertNotEquals(lands.first { it.id == b.parent }.biome, b.biome)
                assertEquals(3, b.story.size)
            }
        }
    }

    @Test
    fun `이름 조합이 바닥나면 차례를 붙인다`() {
        val lands = history(seed = 1, steps = 500)
        assertTrue(lands.any { it.boss.startsWith("둘째 ") })
        assertEquals(500, lands.map { it.boss }.toSet().size)
    }

    @Test
    fun `끝이 있는 값이 다 차도 길이 끊기지 않는다`() {
        val full =
            WorldProgress(
                species = MAX_SPECIES,
                facilityLevels = MAX_FACILITY_LEVELS,
                towerFloors = MAX_TOWER_FLOORS,
            )
        val finite = setOf(TriggerKind.SpeciesCaught, TriggerKind.FacilityLevels, TriggerKind.TowerFloors)
        val lands =
            history(seed = 5, steps = 60, start = full) {
                assertTrue(
                    it.rumors.filter { r -> r.from != null && r.land() == null }.none { r ->
                        r.trigger.kind in finite && r.from !in written
                    },
                )
            }
        assertEquals(60, lands.size)
    }

    @Test
    fun `모자란 만큼만 남았으면 남은 만큼만 요구한다`() {
        val almost = WorldProgress(species = 47, facilityLevels = MAX_FACILITY_LEVELS)
        val start = startWorld(1, content, almost)
        assertEquals(listOf("glass-orchard"), advanceWorld(start, almost, content, 1).lands.map { it.id })
        val last = advanceWorld(start, almost.copy(species = MAX_SPECIES), content, 1)
        assertEquals(listOf("bell-steppe"), last.lands.map { it.id })
    }

    @Test
    fun `자동 열기를 끄면 소문만 기다린다`() {
        val progress = WorldProgress(days = 1, facilityLevels = 2)
        val waiting = advanceWorld(startWorld(1, content, WorldProgress()), progress, content, 1, autoOpen = false)
        assertTrue(waiting.lands.isEmpty())
        assertEquals(listOf("start-0", "start-2"), waiting.ready)
        assertEquals("glass-orchard", openRumor(waiting, "start-2", content, 1).lands.single().id)
    }

    @Test
    fun `저장했다 읽어도 같다`() {
        val state = play(seed = 9, steps = 30)
        assertEquals(state, Json.decodeFromString<WorldState>(Json.encodeToString(state)))
    }

    @Test
    fun `업데이트로 생긴 땅은 이미 지나간 소문을 되살려 연다`() {
        val (played, progress) = playWithProgress(seed = 3, steps = 30)
        assertTrue(history(seed = 3, steps = 30).any { it.parent == "blind-lighthouse" })
        assertTrue(played.rumors.none { it.id == "blind-lighthouse-0" })
        val old = content.lands.getValue("blind-lighthouse")
        val north = old.copy(id = "north-route", name = "북쪽 항로", biome = "설원")
        val rumors = listOf(old.rumors[0].copy(land = north.id)) + old.rumors.drop(1)
        val updated =
            content.copy(lands = content.lands + (old.id to old.copy(rumors = rumors)) + (north.id to north))
        val hint = old.rumors[0].hint
        val before = played.copy(legends = played.legends + hint)

        val back = advanceWorld(before, progress, updated, 1, autoOpen = false)

        assertEquals(1, back.rumors.count { it.id == "blind-lighthouse-0" })
        assertTrue(hint !in back.legends)
        assertEquals(back, advanceWorld(back, progress, updated, 1, autoOpen = false))
        val opened = openRumor(back, "blind-lighthouse-0", updated, 1)
        assertEquals("north-route", opened.current()?.id)
        assertEquals("blind-lighthouse", opened.current()?.parent)
        assertEquals(opened, advanceWorld(opened, progress, updated, 1))
    }

    @Test
    fun `되살린 소문은 지금까지의 진행도를 기준으로 센다`() {
        val old = content.lands.getValue("salt-coast")
        assertEquals(TriggerKind.SpeciesCaught, old.rumors[1].trigger.kind)
        val north = content.lands.getValue("blind-lighthouse").copy(id = "north-route", name = "북쪽 항로")
        val rumors = old.rumors.mapIndexed { i, it -> if (i == 1) it.copy(land = north.id) else it }
        val updated =
            content.copy(lands = content.lands + (old.id to old.copy(rumors = rumors)) + (north.id to north))
        val played = WorldState(1, lands = listOf(openLand("salt-coast").copy(closed = true)))
        val progress = WorldProgress(clearedLands = setOf("salt-coast"), species = 40)

        val back = advanceWorld(played, progress, updated, 1, autoOpen = false)

        assertEquals(40, back.rumors.single { it.id == "salt-coast-1" }.baseline)
        assertTrue("salt-coast-1" !in back.ready)
    }

    @Test
    fun `시작 소문의 땅이 사라지면 열지 않고 버린다`() {
        val gone = content.copy(lands = content.lands - "salt-coast")
        val waiting = startWorld(1, content, WorldProgress()).copy(ready = listOf("start-0"))
        assertEquals(waiting, openRumor(waiting, "start-0", gone, 1))
        val state = advanceWorld(waiting, WorldProgress(), gone, 1)
        assertEquals(listOf("start-1", "start-2"), state.rumors.map { it.id })
        assertTrue(state.ready.isEmpty())
        assertTrue(state.lands.isEmpty())
        val restored = advanceWorld(state, WorldProgress(), content, 1)
        assertEquals(listOf("start-1", "start-2", "start-0"), restored.rumors.map { it.id })
    }

    @Test
    fun `소문이 여섯 이하면 하나도 버리지 않는다`() {
        val rumors = (1..4).map(::clearRumor)
        val state = trimmed(rumors)
        assertEquals(rumors, state.rumors)
        assertTrue(state.legends.isEmpty())
    }

    @Test
    fun `최근 셋보다 오래된 땅 끝냄 소문부터 넘친 만큼만 버린다`() {
        val state = trimmed((1..5).map(::clearRumor) + (6..7).map(::dayRumor))
        assertEquals(listOf("끝 1"), state.legends)
        assertEquals(MAX_RUMORS, state.rumors.size)
        val more = trimmed((1..5).map(::clearRumor) + (6..8).map(::dayRumor))
        assertEquals(listOf("끝 1", "끝 2"), more.legends)
        assertEquals(
            listOf("land-3-0", "land-4-0", "land-5-0", "land-6-1", "land-7-1", "land-8-1"),
            more.rumors.map { it.id },
        )
    }

    @Test
    fun `다음은 다른 조건의 오래된 소문을 버린다`() {
        val state = trimmed((1..2).map(::clearRumor) + (3..9).map(::dayRumor))
        assertEquals(listOf("날 3", "날 4", "날 5"), state.legends)
    }

    @Test
    fun `땅 끝냄 소문은 최근 셋을 남기고 다른 조건을 먼저 버린다`() {
        val state = trimmed((1..5).map(::clearRumor) + (6..9).map(::dayRumor))
        assertEquals(listOf("끝 1", "끝 2", "날 6"), state.legends)
    }

    @Test
    fun `직접 쓴 땅으로 가는 소문과 가장 새 땅 끝냄 소문은 남는다`() {
        val start = content.lands.keys.map { WrittenRumor("길 $it", Trigger(TriggerKind.DaysTogether, 100), it) }
        val world = content.copy(start = start)
        val authored = startWorld(1, world, WorldProgress()).rumors
        val state = trimmed(authored + (1..3).map(::clearRumor), world)
        assertEquals(listOf("끝 1", "끝 2"), state.legends)
        assertEquals(authored + clearRumor(3), state.rumors)
    }

    @Test
    fun `다른 조건을 먼저 골라도 채운 땅 끝냄 소문은 여섯 이하에서 남는다`() {
        var progress = WorldProgress()
        var state = startWorld(4, content, progress)
        repeat(80) {
            progress = progress.grow()
            val next = advanceWorld(state, progress, content, it, autoOpen = false)
            if (next.legends.size > state.legends.size) assertEquals(MAX_RUMORS, next.rumors.size, "step $it")
            val ready = next.rumors.filter { r -> r.id in next.ready }
            val pick = ready.firstOrNull { r -> r.trigger.kind != TriggerKind.LandCleared } ?: ready.firstOrNull()
            state = if (pick == null) next else openRumor(next, pick.id, content, it)
            state.current()?.let { land -> progress = progress.clear(land) }
        }
    }

    @Test
    fun `만든 땅의 세력은 부모를 잇기도 하고 바뀌기도 한다`() {
        val inherited =
            (1L..20L).flatMap { seed ->
                val lands = history(seed, 30)
                val byId = lands.associateBy { it.id }
                lands.filter { it.id !in written }.map {
                    it.faction ==
                        byId
                            .getValue(
                                requireNotNull(it.parent),
                            ).faction
                }
            }
        assertEquals(setOf(true, false), inherited.toSet())
    }

    @Test
    fun `만든 땅의 이야기는 부모보다 오래된 조상도 부른다`() {
        val lands = (1L..20L).map { history(it, 40) }
        val namesOlder =
            lands.any { world ->
                val byId = world.associateBy { it.id }
                world.filter { it.id !in written }.any { land ->
                    val parent = byId.getValue(requireNotNull(land.parent))
                    generateSequence(parent.parent?.let(byId::get)) { it.parent?.let(byId::get) }
                        .any { old -> land.story.any { old.name in it || old.boss in it } }
                }
            }
        assertTrue(namesOlder)
    }

    @Test
    fun `보스 다시 잡기는 그 땅에서 소문이 생긴 뒤의 횟수로 센다`() {
        val start = WorldState(1, lands = listOf(openLand("root-city")))
        val world = content.copy(start = emptyList())
        val base = WorldProgress(clearedLands = setOf("root-city"), rematches = mapOf("root-city" to 2))
        val closed = advanceWorld(start, base, world, 1, autoOpen = false)
        assertEquals(2, closed.rumors.single { it.id == "root-city-1" }.baseline)
        val short = advanceWorld(closed, base.copy(rematches = mapOf("root-city" to 4)), world, 1, autoOpen = false)
        assertEquals(listOf("root-city-0"), short.ready)
        val met = advanceWorld(short, base.copy(rematches = mapOf("root-city" to 5)), world, 1, autoOpen = false)
        assertEquals(listOf("root-city-0", "root-city-1"), met.ready)
    }

    @Test
    fun `같은 시드의 한국어 글은 예전과 한 글자도 다르지 않다`() {
        var last = WorldState(5)
        val lands = history(5, 200) { last = it }
        val texts =
            lands.flatMap { listOf(it.name, it.boss, it.midBoss, it.faction) + it.story } +
                last.rumors.map { it.hint } + last.legends
        assertEquals(-545213564, texts.joinToString("|").hashCode())
    }

    @Test
    fun `받침에 맞는 조사를 고른다`() {
        fun fill(
            word: String,
            josa: String,
        ) = fillText("{땅}{$josa}", mapOf("땅" to word))
        assertEquals("섬이", fill("섬", "이/가"))
        assertEquals("만은", fill("만", "은/는"))
        assertEquals("바다는", fill("바다", "은/는"))
        assertEquals("숲과", fill("숲", "과/와"))
        assertEquals("우물로", fill("우물", "으로/로"))
        assertEquals("섬으로", fill("섬", "으로/로"))
        assertEquals("고개로", fill("고개", "으로/로"))
        assertEquals("핀이다", fill("핀", "이다/다"))
        assertEquals("시이다", fill("시이", "이다/다"))
        assertEquals("상단이었", fill("상단", "이었/였"))
        assertEquals("수도회였", fill("수도회", "이었/였"))
    }
}
