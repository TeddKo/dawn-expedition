package dawn.desktop

import dawn.core.statusbar.Activity
import dawn.core.usage.Assignment
import dawn.core.usage.LimitChoice
import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.game.Presence
import dawn.desktop.settings.RowSetting
import dawn.desktop.settings.SettingsStore
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UsageSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private const val MINUTE = 60_000L

@OptIn(ExperimentalPathApi::class)
class AppModelTest {
    private val folder: Path = createTempDirectory()
    private val file = folder.resolve("settings.json")
    private var now = 1_000 * MINUTE
    private var statusline = emptyList<LimitReading>()
    private var failure: Exception? = null
    private var snapshot =
        UsageSnapshot(
            limits =
                listOf(
                    reading(Tool.Claude, LimitWindow.Session, used = 20.0),
                    reading(Tool.Claude, LimitWindow.Weekly, used = 40.0),
                    reading(Tool.Codex, LimitWindow.Weekly, used = 90.0),
                ),
            tokensByDay = mapOf(Tool.Claude to emptyMap(), Tool.Codex to emptyMap()),
            activeBuckets = emptyList(),
            recentTokens = 0,
            lastUsedAt = mapOf(Tool.Claude to now, Tool.Codex to now - MINUTE),
            specialModelAt = mapOf(Tool.Claude to now - 10 * MINUTE),
            unreadable = setOf(Tool.Codex),
        )

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun reading(
        tool: Tool,
        window: LimitWindow,
        used: Double,
        readAt: Long = 0,
    ) = LimitReading(LimitId(tool, window), used, resetsAt = null, readAt)

    private fun model() =
        AppModel(
            SettingsStore(file),
            collect = { failure?.let { throw it } ?: snapshot },
            statusline = { statusline },
            clock = { now },
        )

    private fun refreshed(model: AppModel = model()) = model.also { runBlocking { it.refresh() } }

    private fun AppModel.hero(window: LimitWindow) =
        update { it.copy(assignment = Assignment(hero = LimitChoice(window))) }

    private fun AppModel.main(tool: Tool) = update { it.copy(leaderTool = tool) }

    @Test
    fun `원정대장의 연결만 바꿔도 환수의 상태는 같다`() {
        val model = refreshed()
        val before = model.state.value
        assertEquals(60, before.hero.health?.leftPercent)
        assertEquals(80, before.pet.health?.leftPercent)

        model.hero(LimitWindow.Session)
        assertEquals(
            80,
            model.state.value.hero.health
                ?.leftPercent,
        )
        assertEquals(before.pet, model.state.value.pet)
    }

    @Test
    fun `특별 모델을 10분 안에 쓴 도구의 캐릭터만 빛난다`() {
        val model = refreshed()
        assertEquals(true, model.state.value.pet.halo)
        model.main(Tool.Codex)
        assertEquals(false, model.state.value.pet.halo)

        model.main(Tool.Claude)
        now += 1
        assertEquals(
            false,
            refreshed(model)
                .state.value.pet.halo,
        )
    }

    @Test
    fun `메인 도구가 자동이면 최근 토큰이 가장 많은 도구가 대장이고 저장하지 않는다`() {
        snapshot = snapshot.copy(recentByTool = mapOf(Tool.Claude to 1L, Tool.Codex to 2L))
        val model = refreshed()
        assertEquals(Tool.Codex, model.state.value.party.leader)
        assertNull(model.state.value.settings.leaderTool)
        assertEquals(
            10,
            model.state.value.pet.health
                ?.leftPercent,
        )
        assertEquals(
            listOf(Tool.Claude),
            model.state.value.allies
                .map { it.tool },
        )
        assertEquals(
            60,
            model.state.value.allies
                .single()
                .status.health
                ?.leftPercent,
        )
    }

    @Test
    fun `고정한 메인 도구는 쓰는 도구가 바뀌어도 대장이고 끄면 다른 도구가 선다`() {
        snapshot = snapshot.copy(recentByTool = mapOf(Tool.Claude to 9L))
        val model = refreshed()
        model.main(Tool.Codex)
        assertEquals(Tool.Codex, model.state.value.party.leader)
        assertEquals(Tool.Codex, SettingsStore(file).load().leaderTool)

        model.update { it.copy(disabledTools = setOf(Tool.Codex)) }
        assertEquals(Tool.Claude, model.state.value.party.leader)
        assertEquals(Tool.Codex, model.state.value.settings.leaderTool)
    }

    @Test
    fun `쉬기로 둔 도구는 쓰는 중에도 장면에 없다`() {
        val model = refreshed()
        model.update { it.copy(presence = mapOf(Tool.Codex to Presence.Rest)) }
        assertEquals(emptyList(), model.state.value.allies)
    }

    @Test
    fun `쓰기를 멈춘 도구는 다음 수집에서 빠진다`() {
        val model = refreshed()
        assertEquals(1, model.state.value.allies.size)
        snapshot = snapshot.copy(lastUsedAt = mapOf(Tool.Claude to now + 11 * MINUTE, Tool.Codex to now))
        now += 11 * MINUTE
        assertEquals(
            emptyList(),
            refreshed(model)
                .state.value.allies,
        )
    }

    @Test
    fun `대장이 리타이어하면 대원의 기력을 보여주고 모두 쉬면 리타이어 활동이다`() {
        val day = 24 * 60 * MINUTE

        fun full(tool: Tool) = LimitReading(LimitId(tool, LimitWindow.Session), 100.0, now + day, readAt = now)
        snapshot =
            snapshot.copy(
                limits = listOf(full(Tool.Claude)),
                lastUsedAt =
                    mapOf(
                        Tool.Claude to now - MINUTE,
                        Tool.Codex to now - MINUTE,
                    ),
            )
        val model = refreshed()
        assertEquals(Tool.Codex, model.state.value.party.leader)
        assertNull(model.state.value.pet.health)

        snapshot = snapshot.copy(limits = listOf(full(Tool.Claude), full(Tool.Codex)))
        assertEquals(
            Activity.Retired,
            refreshed(model)
                .state.value.activity.activity,
        )

        now += day
        assertEquals(
            Activity.Growth,
            refreshed(model)
                .state.value.activity.activity,
        )
        now += 10_000
        assertEquals(
            false,
            refreshed(model)
                .state.value.activity.activity == Activity.Growth,
        )
    }

    @Test
    fun `끈 도구는 기력과 목록에서 빠진다`() {
        val model = refreshed()
        model.update { it.copy(disabledTools = setOf(Tool.Claude)) }
        val state = model.state.value
        assertEquals(10, state.pet.health?.leftPercent)
        assertEquals(false, state.pet.halo)
        assertEquals(listOf(Tool.Codex), state.usage?.limits?.map { it.id.tool })
        assertEquals(setOf(Tool.Codex), state.usage?.tokensByDay?.keys)
        assertEquals(setOf(Tool.Codex), state.usage?.lastUsedAt?.keys)

        model.update { it.copy(disabledTools = emptySet()) }
        assertEquals(
            80,
            model.state.value.pet.health
                ?.leftPercent,
        )
    }

    @Test
    fun `상태줄 한도와 기록 한도 가운데 새 값을 쓴다`() {
        statusline = listOf(reading(Tool.Claude, LimitWindow.Session, used = 50.0, readAt = 1))
        val model = refreshed()
        assertEquals(
            50,
            model.state.value.pet.health
                ?.leftPercent,
        )
        assertEquals(
            3,
            model.state.value.usage
                ?.limits
                ?.size,
        )

        statusline = listOf(reading(Tool.Claude, LimitWindow.Session, used = 70.0, readAt = -1))
        assertEquals(
            80,
            refreshed(model)
                .state.value.pet.health
                ?.leftPercent,
        )
    }

    @Test
    fun `쉬는 세션의 옛 사용률은 기력을 올리지 않고 리셋은 올린다`() {
        fun session(
            used: Double,
            resetsAt: Long,
            readAt: Long,
        ) = listOf(LimitReading(LimitId(Tool.Claude, LimitWindow.Session), used, resetsAt, readAt))
        val reset = now + 60 * MINUTE

        fun AppModel.left() =
            refreshed(this)
                .state.value.pet.health
                ?.leftPercent
        snapshot = snapshot.copy(limits = emptyList())
        statusline = session(used = 80.0, reset, readAt = now)
        val model = model()
        assertEquals(20, model.left())

        statusline = session(used = 30.0, reset, readAt = now + MINUTE)
        assertEquals(20, model.left())
        assertEquals(20, model().left(), "다시 켠 뒤")

        statusline = session(used = 5.0, reset + 300 * MINUTE, readAt = now + 2 * MINUTE)
        assertEquals(95, model.left())
    }

    @Test
    fun `상태줄에서 처음 100퍼센트를 읽은 시각을 유지한다`() {
        val reset = now + 60 * MINUTE

        fun full(readAt: Long) = listOf(LimitReading(LimitId(Tool.Claude, LimitWindow.Session), 100.0, reset, readAt))

        fun AppModel.fullAt(): Long? =
            refreshed(this)
                .state.value.usage
                ?.limits
                ?.single()
                ?.fullAt
        snapshot = snapshot.copy(limits = emptyList())
        statusline = full(now)
        val model = model()
        val first = now
        assertEquals(first, model.fullAt())
        statusline = full(now + MINUTE)
        assertEquals(first, model.fullAt())
    }

    @Test
    fun `수집이 실패하면 마지막 값을 유지한다`() {
        val model = refreshed()
        val before = model.state.value
        failure = IllegalStateException()
        assertEquals(before, refreshed(model).state.value)
    }

    @Test
    fun `처음 수집이 실패하면 기력이 없다`() {
        failure = IllegalStateException()
        val state = refreshed().state.value
        assertNull(state.usage)
        assertNull(state.pet.health)
    }

    @Test
    fun `갱신할 때 Claude 연결 상태를 읽는다`() {
        var link = LinkStatus.NotConnected
        val model = AppModel(SettingsStore(file), { snapshot }, { statusline }, { now }) { link }
        assertEquals(LinkStatus.NotConnected, model.state.value.claudeLink)

        link = LinkStatus.Connected
        assertEquals(LinkStatus.Connected, refreshed(model).state.value.claudeLink)
    }

    @Test
    fun `취소는 다시 던진다`() {
        failure = CancellationException()
        assertFailsWith<CancellationException> { refreshed() }
    }

    @Test
    fun `갱신한 시각은 설정을 바꿔도 남는다`() {
        val model = model()
        assertEquals(null, model.state.value.refreshedAt)
        runBlocking { model.refresh() }
        val at = model.state.value.refreshedAt
        assertEquals(false, at == null)
        model.update { it.copy(showUsed = true) }
        assertEquals(at, model.state.value.refreshedAt)
    }

    @Test
    fun `바꾼 설정은 저장된다`() {
        model().update { it.copy(showUsed = true) }
        assertEquals(
            true,
            model()
                .state.value.settings.showUsed,
        )
    }

    @Test
    fun `여러 스레드에서 바꿔도 저장한 설정은 상태와 같다`() {
        val model = model()
        repeat(20) { round ->
            (0 until 8)
                .map { index ->
                    thread {
                        repeat(10) { step ->
                            model.update { it.copy(rows = it.rows + RowSetting("$round-$index-$step", true)) }
                        }
                    }
                }.forEach { it.join() }

            assertEquals(model.state.value.settings, SettingsStore(file).load(), "$round")
        }
    }

    @Test
    fun `활동은 사용 기록으로 정한다`() {
        snapshot = snapshot.copy(recentTokens = 7_300_000)
        val model = model()
        assertEquals(Activity.Resting, model.state.value.activity.activity)
        assertEquals(
            Activity.Onslaught,
            refreshed(model)
                .state.value.activity.activity,
        )

        now += 11 * MINUTE
        assertEquals(
            Activity.Upkeep,
            refreshed(model)
                .state.value.activity.activity,
        )
    }

    @Test
    fun `60초마다 갱신한다`() {
        val pauses = mutableListOf<Long>()
        val model = model()
        assertFailsWith<CancellationException> {
            runBlocking {
                model.run { millis ->
                    pauses += millis
                    if (pauses.size == 2) throw CancellationException()
                    snapshot = snapshot.copy(recentTokens = 7)
                }
            }
        }
        assertEquals(listOf(MINUTE, MINUTE), pauses)
        assertEquals(
            7,
            model.state.value.usage
                ?.recentTokens,
        )
    }
}
