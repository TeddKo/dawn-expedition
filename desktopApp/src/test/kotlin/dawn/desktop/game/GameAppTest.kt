package dawn.desktop.game

import dawn.core.game.Gender
import dawn.core.statusbar.Activity
import dawn.core.usage.Tool
import dawn.desktop.AppModel
import dawn.desktop.settings.SettingsStore
import dawn.desktop.statusbar.cast
import dawn.desktop.statusbar.pictureOf
import dawn.desktop.usage.TokenEvent
import dawn.desktop.usage.UsageSnapshot
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val START = 20_000L * 24 * 60 * MINUTE + 3 * MINUTE

class GameAppTest {
    private val folder = Files.createTempDirectory("app")
    private var now = START
    private val events = mutableListOf(event(Tool.Claude, START - MINUTE))

    private fun event(
        tool: Tool,
        at: Long,
    ) = TokenEvent("$tool:$at", tool, "m", at, 1_000_000)

    private fun usage(): UsageSnapshot {
        val seen = events.filter { it.at < now }
        val recent = seen.filter { it.at > now - 10 * MINUTE }.groupBy { it.tool }
        return UsageSnapshot(
            emptyList(),
            emptyMap(),
            emptyList(),
            0,
            seen.groupBy { it.tool }.mapValues { (_, own) -> own.maxOf { it.at } },
            emptyMap(),
            emptySet(),
            recentByTool = recent.mapValues { (_, own) -> own.sumOf { it.tokens } },
            events = seen,
        )
    }

    private val model =
        AppModel(
            SettingsStore(folder.resolve("settings.json")),
            collect = { usage() },
            statusline = { emptyList() },
            clock = { now },
            game = GameStore(folder, clock = { now }, newSeed = { 3L }),
            zoneOffset = { 0 },
        )

    private fun refresh() = runBlocking { model.refresh() }

    private fun hire(
        tool: Tool,
        name: String,
        look: Int,
    ) = runBlocking {
        val offer =
            model.state.value.hires
                .single { it.tool == tool }
        val job = offer.jobs[1].key
        model.create(NewHero(tool, name, Gender.Undisclosed, look, job, offer.traits[0].key, offer.eggs[2].key))
    }

    @Test
    fun `원정대장을 만들면 장면에 만든 캐릭터와 환수가 선다`() {
        refresh()
        val offer =
            model.state.value.hires
                .first()
        assertTrue(offer.first)
        assertEquals(Tool.Claude, offer.tool)
        val placeholder = pictureOf(model.state.value, 0, dark = false).cast.map { it.sprite }
        assertEquals(listOf("archer-f2a", "kkamu-2"), placeholder)
        assertTrue(hire(Tool.Claude, "Ari", look = 1))
        val state = model.state.value
        assertEquals(emptyList(), state.hires)
        assertEquals(Activity.Growth, state.activity.activity)
        val cast = pictureOf(state, 0, dark = false).cast.map { it.sprite }
        assertEquals("${offer.jobs[1].key}-m1", cast[0])
        assertEquals("${offer.eggs[2].key}-1", cast[1])
    }

    @Test
    fun `다른 도구를 쓰면 자리가 열리고 최근에 쓴 도구가 모두 싸운다`() {
        refresh()
        hire(Tool.Claude, "Ari", look = 0)
        events += event(Tool.Codex, now + MINUTE)
        now += 20 * MINUTE
        events += event(Tool.Claude, now - 2 * MINUTE)
        events += event(Tool.Codex, now - MINUTE)
        refresh()
        val offer =
            model.state.value.hires
                .single()
        assertEquals(Tool.Codex, offer.tool)
        assertTrue(!offer.first)
        // 캐릭터가 없는 도구는 싸우지 않음.
        assertEquals(listOf(Tool.Claude), model.state.value.party.shown)
        assertTrue(hire(Tool.Codex, "Bo", look = 1))
        assertEquals(listOf(Tool.Claude, Tool.Codex), model.state.value.party.shown)
        model.update { it.copy(leaderTool = Tool.Codex) }
        assertEquals(Tool.Codex, model.state.value.party.leader)
        assertEquals(2, pictureOf(model.state.value, 0, dark = false).cast.size - 1)
    }

    @Test
    fun `원정이 싸우면 장면과 상태바에 마지막 전투가 보이고 팝업에 지난 일이 뜬다`() {
        refresh()
        hire(Tool.Claude, "Ari", look = 0)
        runBlocking { model.looked() }
        assertEquals(null, model.state.value.report)
        for (minute in 1..90) {
            now += MINUTE
            events += event(Tool.Claude, now - 1)
            if (minute % 10 == 0) refresh()
        }
        refresh()
        runBlocking { model.looked() }
        val state = model.state.value
        val game = checkNotNull(state.game)
        assertTrue(game.stage > 1, "stage ${game.stage}")
        val picture = pictureOf(state, 0, dark = false)
        assertEquals(game.stage, picture.stage)
        assertSame(game.reel, picture.reel)
        assertEquals(game.reelCast.first().sprite, picture.cast.first().sprite)
        val report = checkNotNull(state.report)
        assertTrue(report.stages > 0 && report.gold > 0, "$report")
        val reel = game.reel
        refresh()
        assertSame(
            reel,
            model.state.value.game
                ?.reel,
        )
    }

    @Test
    fun `원정대를 만들기 전에는 게임이 앱에 영향을 주지 않는다`() {
        refresh()
        assertEquals(Tool.Claude, model.state.value.party.leader)
        assertEquals(emptyMap(), model.state.value.sprites)
    }
}
