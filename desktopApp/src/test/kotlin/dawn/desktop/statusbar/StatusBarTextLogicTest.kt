package dawn.desktop.statusbar

import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.Health
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitId
import dawn.core.usage.LimitWindow
import dawn.core.usage.Retirement
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.game.Member
import dawn.desktop.game.Party
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.NumberSource
import dawn.desktop.usage.UsageSnapshot
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MINUTE = 60_000L

class StatusBarTextLogicTest {
    private val today = LocalDate.of(2020, 1, 20)

    private fun health(
        left: Int,
        level: HealthLevel,
    ) = Health(LimitId(Tool.Claude, LimitWindow.Session), left, level, resetsAt = null, readAt = 0)

    private val state =
        AppState(
            AppSettings(),
            UsageSnapshot(
                limits = emptyList(),
                tokensByDay = mapOf(Tool.Claude to mapOf(today to 48_000_000L), Tool.Codex to mapOf(today to 200_000L)),
                activeBuckets = emptyList(),
                recentTokens = 0,
                lastUsedAt = emptyMap(),
                specialModelAt = emptyMap(),
                unreadable = emptySet(),
            ),
            hero = ActorStatus(health(8, HealthLevel.Critical), halo = false),
            pet = ActorStatus(health(58, HealthLevel.Healthy), halo = true),
            activity = ActivityState(Activity.Patrol, since = 0),
        )

    private fun picture(source: NumberSource) =
        pictureOf(state.copy(settings = AppSettings(numberSource = source)), frame = 1, dark = true)

    @Test
    fun `상태를 그림에 옮긴다`() {
        assertEquals(
            StatusBarPicture(
                Activity.Patrol,
                frame = 1,
                number = 58,
                dark = true,
                hero = ActorLook(0.08f, HealthLevel.Critical, halo = false),
                pet = ActorLook(0.58f, HealthLevel.Healthy, halo = true),
                numberLevel = HealthLevel.Healthy,
            ),
            picture(NumberSource.Pet),
        )
    }

    @Test
    fun `숫자는 고른 캐릭터를 따르고 끌 수 있다`() {
        assertEquals(8 to HealthLevel.Critical, picture(NumberSource.Hero).let { it.number to it.numberLevel })
        assertNull(picture(NumberSource.Off).number)
        assertNull(picture(NumberSource.Today).number)
    }

    @Test
    fun `스테이지를 옮기고 휴식 그림도 프레임을 옮긴다`() {
        val resting = state.copy(activity = ActivityState(Activity.Resting, since = 0))
        assertEquals(31, pictureOf(resting, frame = 1, dark = true, stage = 31).stage)
        assertEquals(2, pictureOf(resting, frame = 2, dark = true).frame)
    }

    @Test
    fun `리타이어하면 메인 도구의 창과 남은 시간을 옮긴다`() {
        fun retired(
            until: Long?,
            source: NumberSource = NumberSource.Pet,
            frame: Int = 1,
        ) = pictureOf(
            state.copy(
                settings = AppSettings(numberSource = source),
                activity = ActivityState(Activity.Retired, since = 0),
                party =
                    Party(Tool.Codex, null, listOf(Member(Tool.Codex, Retirement(LimitWindow.Weekly, until))), 0),
            ),
            frame,
            dark = true,
            now = MINUTE,
        )
        val picture = retired(135 * MINUTE)
        assertEquals("2:14", picture.timeLeft)
        assertEquals(LimitWindow.Weekly to Tool.Codex, picture.rest to picture.tool)
        assertNull(picture.numberLevel)
        assertEquals(picture.copy(frame = 2), retired(135 * MINUTE, frame = 2))
        assertEquals("23:59", retired(24 * 60 * MINUTE).timeLeft)
        assertEquals("3D", retired(MINUTE + 3 * 24 * 60 * MINUTE).timeLeft)
        assertEquals("0:00", retired(0).timeLeft)
        assertEquals("", retired(null).timeLeft)
        assertEquals("", retired(135 * MINUTE, NumberSource.Off).timeLeft)
        assertEquals("2:14", retired(135 * MINUTE, NumberSource.Today).timeLeft)
    }

    @Test
    fun `대원이 대장을 대신하면 그 도구의 모습과 깃발이다`() {
        val party = Party(Tool.Claude, Tool.Codex, listOf(Member(Tool.Codex, null)), 50)
        val picture = pictureOf(state.copy(party = party), frame = 1, dark = true)
        assertEquals(Tool.Codex to true, picture.tool to picture.acting)
    }

    @Test
    fun `툴팁은 환수의 기력을 알린다`() {
        assertEquals("Claude 기력 58%", tooltipText(state, today))
    }

    @Test
    fun `기력이 없으면 툴팁은 오늘 토큰을 알린다`() {
        val none = state.copy(pet = ActorStatus(health = null, halo = false))
        assertEquals("오늘 48.2M 토큰", tooltipText(none, today))
        assertEquals("새벽 원정대", tooltipText(none.copy(usage = null), today))
    }
}
