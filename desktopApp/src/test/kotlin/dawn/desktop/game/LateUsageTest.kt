package dawn.desktop.game

import dawn.core.game.Gender
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.AppModel
import dawn.desktop.settings.SettingsStore
import dawn.desktop.usage.TokenEvent
import dawn.desktop.usage.UsageRoots
import dawn.desktop.usage.UsageSnapshot
import dawn.desktop.usage.UsageStore
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR
private const val START = 20_000L * DAY + 9 * HOUR + 3 * MINUTE

/** 토큰 2백만의 별빛. */
private const val LIGHT = 100L

private class LateApp(
    logs: Boolean = false,
) {
    val folder = Files.createTempDirectory("late")
    var now = START
    var zone = 0L
    val events = mutableListOf<TokenEvent>()
    val claude = folder.resolve("claude").createDirectories()
    private val usage =
        UsageStore(UsageRoots(claude, folder.resolve("codex")), folder.resolve("usage.json"), ZoneOffset.UTC)
    val store = GameStore(folder, clock = { now }, newSeed = { 3L })
    val model =
        AppModel(
            SettingsStore(folder.resolve("settings.json")),
            collect = { at ->
                if (logs) {
                    usage.refreshFor(store, at)
                } else {
                    val seen = events.filter { it.at < at }
                    val last = seen.groupBy { it.tool }.mapValues { (_, own) -> own.maxOf { it.at } }
                    UsageSnapshot(emptyList(), emptyMap(), emptyList(), 0, last, emptyMap(), emptySet(), events = seen)
                }
            },
            statusline = { emptyList() },
            clock = { now },
            game = store,
            zoneOffset = { zone },
        )

    fun used(
        tool: Tool,
        at: Long,
    ) {
        events += TokenEvent("$tool:$at", tool, "m", at, 2_000_000)
    }

    /** 지어낸 Claude 기록 파일. 바뀐 시각은 [at]. */
    fun log(at: Long) {
        val line =
            """{"type":"assistant","timestamp":"${Instant.ofEpochMilli(at)}","requestId":"r$at",""" +
                """"message":{"id":"m$at","model":"x","usage":{"input_tokens":2000000,"output_tokens":0}}}"""
        val file = claude.resolve("$at.jsonl")
        file.writeText(line + "\n")
        Files.setLastModifiedTime(file, FileTime.fromMillis(at))
    }

    fun refresh() = runBlocking { model.refresh() }

    fun begin() {
        refresh()
        val offer =
            model.state.value.hires
                .first { it.tool == Tool.Claude }
        val hero =
            NewHero(offer.tool, "새벽", Gender.Female, 0, offer.jobs[0].key, offer.traits[0].key, offer.eggs[0].key)
        runBlocking { model.create(hero) }
    }

    fun run(
        time: Long,
        step: Long = HOUR,
    ) = repeat((time / step).toInt()) {
        now += step
        refresh()
    }

    fun light() =
        store.state.value
            ?.heroes
            ?.values
            ?.sumOf { it.starlight } ?: 0
}

class LateUsageTest {
    private fun started() =
        LateApp().apply {
            used(Tool.Claude, START - MINUTE)
            begin()
        }

    @Test
    fun `며칠 늦게 읽은 기록도 별빛을 모두 받고 한 번만 받는다`() {
        for (age in listOf(3L, 4L, 20L)) {
            val app = started()
            app.run(25 * DAY)
            val before = app.light()
            app.used(Tool.Codex, app.now - age * DAY)

            app.run(2 * HOUR)

            assertEquals(LIGHT, app.light() - before, "${age}일 전")
        }
    }

    @Test
    fun `며칠 끈 도구를 다시 켜면 그동안의 토큰을 모두 받는다`() {
        val app = started()
        app.model.update { it.copy(disabledTools = setOf(Tool.Codex)) }
        for (day in 1..5) app.used(Tool.Codex, START + day * DAY - HOUR)
        app.run(5 * DAY)
        val before = app.light()

        app.model.update { it.copy(disabledTools = emptySet()) }
        app.run(2 * HOUR)

        assertEquals(5 * LIGHT, app.light() - before)
    }

    @Test
    fun `설치 전의 기록은 늦게 읽어도 받지 않는다`() {
        val app = started()
        app.run(5 * DAY)
        val before = app.light()

        app.used(Tool.Codex, START - HOUR)
        app.used(Tool.Claude, START - 2 * HOUR)
        app.used(Tool.Codex, START - 3 * DAY)
        app.run(2 * HOUR)

        assertEquals(0, app.light() - before)
    }

    @Test
    fun `시간대가 바뀐 뒤 늦게 읽은 기록도 한 번만 받는다`() {
        val app = started()
        for (day in 1..3) {
            app.used(Tool.Claude, START + day * DAY - HOUR)
            app.run(DAY)
        }
        // 날마다 별빛이 줄어드는 양이 섞이지 않게 기록이 없는 날에 늦은 기록을 둠.
        app.run(5 * DAY)
        val before = app.light()

        app.zone = HOUR
        app.used(Tool.Claude, app.now - 4 * DAY + HOUR)
        app.run(3 * HOUR)

        assertEquals(LIGHT, app.light() - before)
    }

    @Test
    fun `31일 넘게 끈 도구의 로그 파일도 다시 켜면 모두 받는다`() {
        val app = LateApp(logs = true)
        app.log(START - MINUTE)
        app.begin()
        app.run(HOUR)
        app.model.update { it.copy(disabledTools = setOf(Tool.Claude)) }
        for (day in listOf(1L, 2L, 40L)) app.log(START + day * DAY)
        app.run(45 * DAY, 6 * HOUR)
        val before = app.light()

        app.model.update { it.copy(disabledTools = emptySet()) }
        app.run(2 * HOUR)

        assertEquals(3 * LIGHT, app.light() - before)
    }

    @Test
    fun `본 창의 끝은 core가 늦은 지급을 받는 90일 동안 남긴다`() {
        val memory = FeedMemory(null)
        val end = dawn.core.expedition.EndedWindow(Tool.Codex, LimitWindow.Weekly, START)
        memory.remember(emptyList(), listOf(end), START)

        val (_, ends) = memory.remember(emptyList(), emptyList(), START + 60 * DAY)

        assertEquals(listOf(end), ends)
    }
}
