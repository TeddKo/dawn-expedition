package dawn.desktop.usage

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
import dawn.desktop.game.replayAt
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.TimeFormat
import dawn.desktop.text.KoStrings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

private fun remainingText(millis: Long) = remainingText(millis, KoStrings)

private fun countdownText(
    refreshedAt: Long?,
    now: Long,
) = countdownText(refreshedAt, now, KoStrings)

private fun amountText(
    leftPercent: Int,
    showUsed: Boolean,
) = amountText(leftPercent, showUsed, KoStrings)

class UsageTextLogicTest {
    private val now = at(23, 10)

    private fun at(
        day: Int,
        hour: Int,
    ) = LocalDateTime.of(2026, 12, day, hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun `남은 시간은 큰 단위 둘까지 쓴다`() {
        assertEquals("45분", remainingText(45 * MINUTE))
        assertEquals("4시간 12분", remainingText(4 * HOUR + 12 * MINUTE))
        assertEquals("2일 5시간", remainingText(53 * HOUR + 30 * MINUTE))
        assertEquals("3시간", remainingText(3 * HOUR))
        assertEquals("1분 미만", remainingText(MINUTE - 1))
    }

    private fun partyState(
        vararg members: Member,
        leader: Tool?,
        speed: Int = 100,
        activity: Activity = Activity.Hunting,
    ) = AppState(
        AppSettings(),
        null,
        hero = ActorStatus(null, halo = false),
        pet = ActorStatus(null, halo = false),
        activity = ActivityState(activity, 0),
        party = Party(Tool.Claude, leader, members.toList(), speed),
    )

    @Test
    fun `장면 아래 줄은 활동만 있거나 느려진 속도와 쉬는 대원을 덧붙인다`() {
        val claude = Member(Tool.Claude, null)
        val codex = Member(Tool.Codex, null)
        assertEquals("사냥 중", partyLine(partyState(claude, codex, leader = Tool.Claude), now))
        val ward = Member(Tool.Codex, Retirement(LimitWindow.Session, now + 2 * HOUR))
        assertEquals(
            "사냥 중 · 원정 속도 50% · Codex 요양 중, 2시간 뒤 복귀",
            partyLine(partyState(claude, ward, leader = Tool.Claude, speed = 50), now),
        )
        val spring = Member(Tool.Claude, Retirement(LimitWindow.Weekly, null))
        assertEquals(
            "순찰 중 · 원정 속도 50% · Claude 온천에서 쉬는 중, 다시 쓰면 복귀 · Codex 임시 원정대장",
            partyLine(
                partyState(spring, codex, leader = Tool.Codex, speed = 50, activity = Activity.Patrol),
                now,
            ),
        )
    }

    @Test
    fun `원정대장과 환수의 기력이 모두 다하면 장면 아래 줄은 쉬는 중이라고 쓴다`() {
        val id = LimitId(Tool.Claude, LimitWindow.Session)
        val down = ActorStatus(Health(id, 0, HealthLevel.Down, null, now), halo = false)
        val fine = ActorStatus(Health(id, 80, HealthLevel.Healthy, null, now), halo = false)
        val state = partyState(Member(Tool.Claude, null), leader = Tool.Claude).copy(hero = down, pet = down)
        assertEquals("기력이 다해 쉬는 중", partyLine(state, now))
        assertEquals("사냥 중", partyLine(state.copy(hero = fine), now))
        assertEquals("사냥 중", partyLine(state.copy(pet = fine), now))
        assertEquals("리타이어 중", partyLine(state.copy(activity = ActivityState(Activity.Retired, 0)), now))
    }

    @Test
    fun `전투를 다시 보여 줄 때 장면 아래 줄은 어디서 누구와 싸우는지 쓴다`() {
        val state =
            partyState(Member(Tool.Claude, null), leader = Tool.Claude, speed = 50)
                .copy(game = replayAt(20).view)
        assertEquals("숲 보스 방에서 썩은 고목왕 오르드 상대 중 · 원정 속도 50%", partyLine(state, now))
    }

    @Test
    fun `장면 설명은 원정대장과 환수의 기력이 어느 한도인지 말한다`() {
        val reading = LimitReading(LimitId(Tool.Claude, LimitWindow.Weekly), 60.0, null, now)
        val health = Health(reading.id, 40, HealthLevel.Healthy, null, now)
        val state =
            partyState(Member(Tool.Claude, null), leader = Tool.Claude).copy(
                usage = UsageSnapshot(listOf(reading), emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet()),
                hero = ActorStatus(health, halo = false),
            )
        assertEquals("원정대장 기력: Claude 주간 남음 40% (1시간 안의 값) · 환수 기력: 연결한 한도 없음", energyText(state, now))
        val resting = Member(Tool.Claude, Retirement(LimitWindow.Session, now + HOUR))
        assertEquals("", energyText(state.copy(party = Party(Tool.Claude, Tool.Claude, listOf(resting), 0)), now))
    }

    @Test
    fun `도구 표시는 두 글자이고 서로 다르다`() {
        val marks = Tool.entries.map(::monogram)
        assertEquals(listOf("Cl", "Cx", "Km", "Gk", "Cp"), marks)
        assertEquals(marks.size, marks.toSet().size)
        assertTrue(marks.all { it.length == 2 })
    }

    @Test
    fun `열의 리셋 글은 남은 시간이거나 짧은 시각이다`() {
        fun text(
            resetsAt: Long?,
            exact: Boolean = false,
            format: TimeFormat = TimeFormat.Auto,
        ) = shortResetText(resetsAt, now, exact, format, ZoneOffset.UTC, KoStrings)
        assertEquals("1일 5시간", text(at(24, 15)))
        assertEquals("오후 3:00", text(at(23, 15), exact = true))
        assertEquals("15:00", text(at(23, 15), exact = true, TimeFormat.TwentyFourHour))
        assertEquals("12/24 15:00", text(at(24, 15), exact = true, TimeFormat.TwentyFourHour))
        assertEquals("리셋됨", text(now))
        assertEquals("—", text(null))
    }

    @Test
    fun `갱신까지 남은 초는 올려서 세고 0에서 60 사이다`() {
        assertEquals("갱신 중", countdownText(null, now))
        assertEquals("60초 뒤 갱신", countdownText(now, now))
        assertEquals("42초 뒤 갱신", countdownText(now - 18_500, now))
        assertEquals("0초 뒤 갱신", countdownText(now - 2 * MINUTE, now))
        assertEquals("60초 뒤 갱신", countdownText(now + MINUTE, now))
    }

    @Test
    fun `계정 상태는 연결, 기록 없음, 꺼짐을 가른다`() {
        val state =
            AppState(
                AppSettings(disabledTools = setOf(Tool.Claude)),
                UsageSnapshot(emptyList(), emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet()),
                hero = ActorStatus(null, halo = false),
                pet = ActorStatus(null, halo = false),
                activity = ActivityState(Activity.Resting, 0),
            )
        assertEquals("꺼짐", accountStatus(Tool.Claude, state))
        assertEquals("기록 없음", accountStatus(Tool.Codex, state))
        assertEquals("연결 안 됨", accountStatus(Tool.Claude, state.copy(settings = AppSettings())))
    }

    @Test
    fun `사용과 남음을 바꿔 쓴다`() {
        assertEquals("남음 58%", amountText(58, showUsed = false))
        assertEquals("사용 42%", amountText(58, showUsed = true))
    }

    @Test
    fun `리셋은 남은 시간과 정확한 시각으로 쓴다`() {
        val resetsAt = at(24, 15)

        fun text(
            exact: Boolean,
            format: TimeFormat = TimeFormat.Auto,
        ) = resetText(resetsAt, now, exact, format, ZoneOffset.UTC, KoStrings)
        assertEquals("1일 5시간 뒤 리셋", text(exact = false))
        assertEquals("12월 24일 (목) 오후 3:00 리셋", text(exact = true))
        assertEquals("12월 24일 (목) 오후 3:00 리셋", text(exact = true, TimeFormat.TwelveHour))
        assertEquals("12월 24일 (목) 15:00 리셋", text(exact = true, TimeFormat.TwentyFourHour))
        assertEquals("리셋됨", resetText(now, now, false, TimeFormat.Auto, ZoneOffset.UTC, KoStrings))
        assertEquals("리셋 시각 없음", resetText(null, now, false, TimeFormat.Auto, ZoneOffset.UTC, KoStrings))
    }

    @Test
    fun `토큰은 줄여 쓴다`() {
        assertEquals("999", tokenText(999))
        assertEquals("1.5K", tokenText(1_500))
        assertEquals("48.2M", tokenText(48_200_000))
    }

    @Test
    fun `오늘을 포함한 날짜만 합한다`() {
        val today = LocalDate.of(2026, 12, 23)
        val byDay = mapOf(today to 1L, today.minusDays(6) to 10L, today.minusDays(7) to 100L)
        assertEquals(1, tokensWithin(byDay, today, days = 1))
        assertEquals(11, tokensWithin(byDay, today, days = 7))
        assertEquals(111, tokensWithin(byDay, today, days = 30))
    }
}
