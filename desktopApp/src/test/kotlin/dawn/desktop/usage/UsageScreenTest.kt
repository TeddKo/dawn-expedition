package dawn.desktop.usage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.Health
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Retirement
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.game.Member
import dawn.desktop.game.Party
import dawn.desktop.popup.PopupScreen
import dawn.desktop.settings.AppSettings
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.UiStyle
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val HOUR = 60 * 60_000L
private const val NOW = 500_000 * HOUR

class UsageScreenTest {
    private val today = Instant.ofEpochMilli(NOW).atZone(ZoneId.systemDefault()).toLocalDate()
    private val session = reading(Tool.Claude, LimitWindow.Session, used = 20.0, resetsIn = 2 * HOUR + HOUR / 2)
    private val weekly = reading(Tool.Claude, LimitWindow.Weekly, used = 40.0, resetsIn = 100 * HOUR)

    private fun reading(
        tool: Tool,
        window: LimitWindow,
        used: Double,
        resetsIn: Long,
    ) = LimitReading(LimitId(tool, window), used, NOW + resetsIn, NOW - 3 * 60_000)

    private fun usage(
        limits: List<LimitReading> = listOf(session, weekly),
        unreadable: Set<Tool> = emptySet(),
    ) = UsageSnapshot(
        limits = limits,
        tokensByDay = mapOf(Tool.Claude to mapOf(today to 48_200_000L, today.minusDays(20) to 1_000_000L)),
        activeBuckets = emptyList(),
        recentTokens = 0,
        lastUsedAt = mapOf(Tool.Claude to NOW),
        specialModelAt = emptyMap(),
        unreadable = unreadable,
    )

    private fun health(reading: LimitReading) =
        ActorStatus(
            Health(
                reading.id,
                100 - reading.usedPercent.toInt(),
                HealthLevel.Healthy,
                reading.resetsAt,
                reading.readAt,
            ),
            halo = false,
        )

    private fun state(
        usage: UsageSnapshot? = usage(),
        link: LinkStatus = LinkStatus.Connected,
        settings: AppSettings = AppSettings(),
    ) = AppState(
        settings,
        usage,
        hero = if (usage?.limits.isNullOrEmpty()) ActorStatus(null, false) else health(weekly),
        pet = if (usage?.limits.isNullOrEmpty()) ActorStatus(null, false) else health(session),
        activity = ActivityState(Activity.Resting, 0),
        claudeLink = link,
    )

    private class Screen(
        initial: AppState,
        style: UiStyle,
    ) {
        var state by mutableStateOf(initial)
        var connects = 0
        var copies = 0
        var disconnects = 0
        var refreshes = 0
        var quits = 0
        var time by mutableStateOf(NOW)
        val opened = mutableListOf<Pair<PopupScreen, Tool?>>()
        val scene =
            ControlScene(IntSize(360, 1600)) {
                AppTheme(dark = false) {
                    UsageScreen(
                        state,
                        { NOW },
                        UsageActions(
                            refresh = { refreshes++ },
                            copy = { copies++ },
                            update = { state = state.copy(settings = it(state.settings)) },
                            connectClaude = {
                                connects++
                                true
                            },
                            disconnectClaude = {
                                disconnects++
                                UnlinkResult.Edited
                            },
                            quit = { quits++ },
                        ),
                        clock = { time },
                        open = { screen, tool -> opened += screen to tool },
                    )
                }
            }

        fun texts(): String =
            scene
                .nodes()
                .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                .joinToString("\n") { it.text }
    }

    private fun eachStyle(
        state: AppState,
        block: Screen.(UiStyle) -> Unit,
    ) = listOf(UiStyle.Windows).forEach { style ->
        val screen = Screen(state, style)
        screen.scene.use { screen.block(style) }
    }

    private fun Screen.assertShows(vararg parts: String) {
        val texts = texts()
        parts.forEach { assertTrue(it in texts, "없음: $it\n$texts") }
    }

    private fun Screen.assertHides(vararg parts: String) {
        val texts = texts()
        parts.forEach { assertTrue(it !in texts, "있음: $it\n$texts") }
    }

    /** 막대가 읽어 주는 설명. 한 줄에 보이지 않는 갱신 시각과 소진 예상 포함. */
    private fun Screen.meter(start: String): String =
        scene
            .nodes()
            .filter { SemanticsProperties.ProgressBarRangeInfo in it.config }
            .flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            .first { it.startsWith(start) }

    @Test
    fun `먼저 볼 것이 없으면 모두 여유 있음 한 줄을 보여준다`() =
        eachStyle(state()) {
            assertShows("모두 여유 있음")
            assertHides("곧 떨어짐", "확인 필요", "다 씀")
        }

    @Test
    fun `먼저 볼 것은 떨어짐, 남음, 확인 필요, 다 씀 순서다`() {
        val low = reading(Tool.Claude, LimitWindow.Session, used = 95.0, resetsIn = HOUR)
        val unused = reading(Tool.Claude, LimitWindow.Weekly, used = 10.0, resetsIn = 5 * HOUR)
        val out = reading(Tool.Codex, LimitWindow.Session, used = 100.0, resetsIn = 2 * HOUR)
        eachStyle(state(usage(listOf(low, unused, out)), LinkStatus.Broken)) {
            val order = listOf("곧 떨어짐", "리셋 전에 많이 남음", "확인 필요", "다 씀")
            val tops = order.map { scene.node(it).boundsInWindow.top }
            assertEquals(tops.sorted(), tops, texts())
            assertShows("남음 5%", "1시간", "Claude 한도 연결 깨짐")
            assertHides("모두 여유 있음")
        }
    }

    @Test
    fun `확인 필요의 단추는 그 계정을 연다`() =
        eachStyle(state(usage(unreadable = setOf(Tool.Codex)))) {
            assertShows("Codex 기록을 읽을 수 없음")
            scene.click("확인")
            assertEquals<List<Pair<PopupScreen, Tool?>>>(listOf(PopupScreen.Accounts to Tool.Codex), opened)
        }

    @Test
    fun `한도 줄은 이름이 길어도 열이 맞고 한 줄이다`() {
        val model = session.copy(id = session.id.copy(model = "가".repeat(20)))
        eachStyle(state(usage(listOf(session, weekly, model)))) {
            scene.click("전체")
            val rows = scene.nodes().filter { SemanticsProperties.ProgressBarRangeInfo in it.config }
            assertEquals(1, rows.map { it.boundsInWindow.left to it.boundsInWindow.right }.distinct().size)
            assertEquals(
                scene.node("5시간").boundsInWindow.height,
                scene.node("5시간 · " + "가".repeat(20)).boundsInWindow.height,
            )
        }
    }

    /** 장면이 읽어 주는 설명. */
    private fun Screen.sceneLabel(): String =
        scene
            .nodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            .first { "에서 " in it }

    @Test
    fun `장면과 지금 활동이 탭 위에 있고 장면은 기력의 출처를 말한다`() =
        eachStyle(state().copy(activity = ActivityState(Activity.Hunting, 0))) {
            assertShows("사냥 중")
            assertHides("원정대", "원정 속도")
            assertTrue(scene.node("사냥 중").boundsInWindow.bottom < scene.node("전체").boundsInWindow.top)
            assertTrue("원정대장 기력: Claude 주간 남음 60%" in sceneLabel(), sceneLabel())
            assertTrue("환수 기력: Claude 5시간 남음 80%" in sceneLabel(), sceneLabel())
        }

    @Test
    fun `쉬는 대원과 느려진 원정 속도는 장면 아래 한 줄에 쓴다`() {
        val party =
            Party(
                Tool.Claude,
                Tool.Codex,
                listOf(Member(Tool.Claude, Retirement(LimitWindow.Session, NOW + HOUR)), Member(Tool.Codex, null)),
                50,
            )
        eachStyle(state().copy(party = party)) {
            assertShows("원정 속도 50% · Claude 요양 중, 1시간 뒤 복귀 · Codex 임시 원정대장")
        }
    }

    @Test
    fun `전체에는 도구별 묶음에 계정, 한도, 토큰 줄이 있다`() =
        eachStyle(state()) {
            scene.click("전체")
            assertShows("Claude", "기본 계정", "한도 갱신 3분 전", "5시간", "주간", "오늘", "7일", "30일", "48.2M 토큰", "49.2M 토큰")
            assertHides("뒤 리셋")
            assertTrue("2시간 30분 뒤 리셋 · 갱신 3분 전" in meter("Claude 5시간"))
        }

    @Test
    fun `지금 속도로 리셋 전에 떨어지면 설명에 소진 시각을 쓴다`() {
        val fast = reading(Tool.Claude, LimitWindow.Session, used = 80.0, resetsIn = 150 * 60_000L)
        eachStyle(state(usage(listOf(fast)))) {
            assertTrue("이 속도면 37분 뒤 소진" in meter("Claude 5시간"))
            assertHides("소진")
        }
    }

    @Test
    fun `비율이나 시간을 누르면 표시 방식이 모두 바뀐다`() =
        eachStyle(state()) {
            scene.click("전체")
            scene.click("Claude 5시간 비율 80%")
            assertShows("20%", "40%")
            assertHides("80%")
            assertTrue(state.settings.showUsed)
            scene.click("Claude 5시간 리셋 2시간 30분")
            assertHides("2시간 30분")
            assertTrue(state.settings.exactResetTime)
        }

    @Test
    fun `읽을 수 없는 도구는 0이 아니라 읽을 수 없음이다`() {
        val broken = usage(limits = emptyList(), unreadable = setOf(Tool.Codex))
        eachStyle(state(broken)) {
            assertShows("Codex 기록을 읽을 수 없음")
            scene.click("전체")
            assertShows("읽을 수 없음")
            assertHides("0 토큰")
        }
    }

    @Test
    fun `한도가 없는 도구는 이유 한 줄과 Claude의 연결 단추를 보여준다`() =
        eachStyle(state(usage(limits = emptyList()), LinkStatus.NotConnected)) {
            assertHides("모두 여유 있음")
            scene.click("전체")
            assertShows("한도 연결 안 됨", "Codex를 사용하면 한도가 표시됨")
            assertHides("settings.json")
            scene.click("연결")
            assertEquals<List<Pair<PopupScreen, Tool?>>>(listOf(PopupScreen.Accounts to Tool.Claude), opened)
            assertEquals(0, connects)
        }

    @Test
    fun `연결했지만 읽은 한도가 없으면 기다리는 이유를 보여준다`() =
        eachStyle(state(usage(limits = emptyList()))) {
            assertTrue("원정대장 기력: 연결한 한도 없음" in sceneLabel(), sceneLabel())
            scene.click("전체")
            assertShows("Claude Code가 응답하면 한도가 표시됨")
            assertNull(scene.find("연결"))
        }

    @Test
    fun `처음 수집하기 전에는 읽는 중이라고 알린다`() =
        eachStyle(state(usage = null)) {
            assertShows("사용 기록을 읽는 중")
            assertHides("모두 여유 있음")
        }

    @Test
    fun `아래 줄은 다음 갱신까지 남은 초를 보여주고 누르면 바로 갱신한다`() =
        eachStyle(state().copy(refreshedAt = NOW - 18_000)) {
            assertShows("42초 뒤 갱신")
            scene.click("새로 고침")
            assertEquals(1, refreshes)
        }

    @Test
    fun `아래 줄은 내용을 넘겨도 바닥에 있고 Customize는 전체에만 있다`() {
        ControlScene(IntSize(360, 420)) {
            AppTheme(dark = false) {
                UsageScreen(state(), { NOW }, UsageActions({}, {}, {}, { true }, { UnlinkResult.Done }))
            }
        }.use {
            assertNull(it.find("Customize"))
            it.click("전체")
            val footer = it.node("Customize").boundsInWindow
            assertTrue(footer.bottom in 380f..420f, "$footer")
        }
    }

    @Test
    fun `복사와 톱니바퀴 메뉴의 계정, 설정, 종료가 동작한다`() =
        eachStyle(state()) {
            scene.click("복사")
            assertEquals(1, copies)
            listOf("계정", "설정", "종료").forEach {
                scene.click("더 보기")
                scene.choose(it)
            }
            assertEquals<List<Pair<PopupScreen, Tool?>>>(
                listOf(
                    PopupScreen.Accounts to null,
                    PopupScreen.Settings to null,
                ),
                opened,
            )
            assertEquals(1, quits)
        }

    @Test
    fun `복사한 그림에는 계정 이름이 없다`() {
        val named = state(settings = AppSettings(toolNames = mapOf(Tool.Claude to "회사 계정")))
        listOf(false, true).forEach { dark ->
            val a = usagePicture(named, NOW, dark)
            val b = usagePicture(state(), NOW, dark)
            assertContentEquals(pixels(b), pixels(a), "$dark")
            assertEquals(720, a.width)
            val file = File("build/usage/${if (dark) "dark" else "light"}-copy.png")
            file.parentFile.mkdirs()
            ImageIO.write(a, "png", file)
        }
    }

    private fun pixels(image: java.awt.image.BufferedImage) =
        image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
}
