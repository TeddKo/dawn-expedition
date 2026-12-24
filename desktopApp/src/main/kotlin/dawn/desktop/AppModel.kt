package dawn.desktop

import dawn.core.expedition.Usage
import dawn.core.game.GameCommand
import dawn.core.game.GameState
import dawn.core.statusbar.ActivityInput
import dawn.core.statusbar.ActivityState
import dawn.core.statusbar.activityOf
import dawn.core.statusbar.usualPace
import dawn.core.usage.Health
import dawn.core.usage.LimitChoice
import dawn.core.usage.LimitReading
import dawn.core.usage.Tool
import dawn.core.usage.healthOf
import dawn.core.usage.mergeReading
import dawn.core.usage.withFullAt
import dawn.desktop.game.GameAssets
import dawn.desktop.game.GameScope
import dawn.desktop.game.GameStore
import dawn.desktop.game.GameView
import dawn.desktop.game.Hire
import dawn.desktop.game.Member
import dawn.desktop.game.NewHero
import dawn.desktop.game.Party
import dawn.desktop.game.Report
import dawn.desktop.game.SaveTrouble
import dawn.desktop.game.control
import dawn.desktop.game.feedOf
import dawn.desktop.game.gameParty
import dawn.desktop.game.gameViewOf
import dawn.desktop.game.hire
import dawn.desktop.game.hiresOf
import dawn.desktop.game.markOf
import dawn.desktop.game.placeholderParty
import dawn.desktop.game.reportOf
import dawn.desktop.game.spritesOf
import dawn.desktop.game.stamped
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.SettingsStore
import dawn.desktop.text.text
import dawn.desktop.ui.SETTLE_MILLIS
import dawn.desktop.update.InstallPhase
import dawn.desktop.update.InstallResult
import dawn.desktop.update.Offer
import dawn.desktop.update.UpdateState
import dawn.desktop.update.Updates
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UsageSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException

internal const val REFRESH_MILLIS = 60_000L
private const val HALO_MILLIS = 10 * 60_000L
private const val REPORT_KEPT_MILLIS = 10 * 60_000L

/** 화면이 그리는 앱 상태. `usage`는 끈 도구를 뺀 값이고 처음 수집하기 전에는 null. */
data class AppState(
    val settings: AppSettings,
    val usage: UsageSnapshot?,
    val hero: ActorStatus,
    val pet: ActorStatus,
    val activity: ActivityState,
    val claudeLink: LinkStatus = LinkStatus.NotConnected,
    val party: Party = Party(Tool.Claude, Tool.Claude, listOf(Member(Tool.Claude, null)), 100),
    val refreshedAt: Long? = null,
    val allies: List<MemberStatus> = emptyList(),
    val detected: Set<Tool> = setOf(Tool.Claude, Tool.Codex),
    /** 만든 캐릭터의 원정대장과 메인 환수 그림. 없는 도구는 임시 모습. */
    val sprites: Map<Tool, Pair<String, String>> = emptyMap(),
    /** 지금 만들 수 있는 캐릭터 자리. */
    val hires: List<Hire> = emptyList(),
    val saveTrouble: SaveTrouble? = null,
    /** 지금의 원정. 게임을 시작하기 전에는 null. */
    val game: GameView? = null,
    /** 지난번에 팝업을 본 뒤의 일. */
    val report: Report? = null,
    val update: UpdateState? = null,
) {
    /** 화면에 줄을 만드는 도구. Claude와 Codex 밖의 도구는 기록이 있어야 포함. */
    val tools: List<Tool> get() = Tool.entries.filter { it in detected }
}

/** 원정대장과 함께 장면에 있는 다른 도구의 캐릭터. */
data class MemberStatus(
    val tool: Tool,
    val status: ActorStatus,
)

/** 캐릭터 하나의 기력과 빛무리. */
data class ActorStatus(
    val health: Health?,
    val halo: Boolean,
)

/** 설정과 수집한 사용량으로 [state]를 만드는 앱의 상태 보관소. */
class AppModel(
    private val store: SettingsStore,
    private val collect: suspend (Long) -> UsageSnapshot,
    private val statusline: () -> List<LimitReading>,
    private val clock: () -> Long,
    private val game: GameStore? = null,
    private val zoneOffset: (Long) -> Long = ::localOffset,
    private val updates: Updates? = null,
    private val linkStatus: () -> LinkStatus = { LinkStatus.NotConnected },
) {
    @Volatile
    private var view: GameView? = null

    @Volatile
    private var report: Report? = null

    @Volatile
    private var assets: GameAssets? = null

    /** [sendAlerts]를 한 번에 하나씩 실행하는 잠금. */
    internal val alertSending = Mutex()

    private val challenging = Mutex()

    @Volatile
    private var collected: UsageSnapshot? = null

    @Volatile
    private var claudeLink = linkStatus()

    @Volatile
    private var growthStartedAt: Long? = null

    @Volatile
    private var refreshedAt: Long? = null

    @Volatile
    private var offer: Offer? = null

    @Volatile
    private var installPhase = InstallPhase.Ready

    private val mutableState = MutableStateFlow(stateOf(store.load(), previous = null))

    /** 지금 상태. */
    val state: StateFlow<AppState> = mutableState.asStateFlow()

    /** 설정 변경과 저장. 여러 스레드에서 불러도 한 번에 하나씩 처리. */
    @Synchronized
    fun update(change: (AppSettings) -> AppSettings) {
        mutableState.update { stateOf(change(it.settings), it) }
        store.save(mutableState.value.settings)
    }

    /** 사용량 다시 읽기. 실패하면 마지막 값을 유지. */
    suspend fun refresh() {
        try {
            val usage = collect(clock())
            val limits =
                withContext(Dispatchers.IO) {
                    claudeLink = linkStatus()
                    statusline()
                }
            collected = usage.copy(limits = newest(usage.limits + merge(limits)))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
        try {
            play()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 게임의 실패가 사용량 표시를 막지 않음. 저장하지 않은 진행은 다음에 다시 계산.
        }
        refreshedAt = clock()
        mutableState.update { stateOf(it.settings, it) }
    }

    /**
     * 직접 도전. [boss]가 null이면 앞을 막은 지역 보스, 아니면 이긴 보스와 다시.
     *
     * 두 번 누름에 도전권을 두 장 쓰지 않도록, 앞선 도전의 결과가 나오고 [SETTLE_MILLIS]가 지나기 전에 누른 것은 버림.
     */
    suspend fun challenge(boss: String?) {
        if (!challenging.tryLock()) return
        try {
            play { usage, now -> challenge(boss, usage, now) }
            mutableState.update { stateOf(it.settings, it) }
            delay(SETTLE_MILLIS)
        } finally {
            challenging.unlock()
        }
    }

    /**
     * 지금까지의 원정. 오래 꺼져 있었으면 최대 30일을 저장소의 스레드에서 계산.
     *
     * [then]은 계산한 바로 뒤에 같은 입력으로 하는 일.
     */
    private suspend fun play(then: GameScope.(Usage, Long) -> Unit = { _, _ -> }) {
        val store = game ?: return
        val content = store.assets()
        assets = content
        store.load()
        val usage = collected ?: return
        // 밀린 계산을 기다리지 않고 사용량을 먼저 보임.
        mutableState.update { stateOf(it.settings, it) }
        val settings = mutableState.value.settings
        val now = clock()
        store.update {
            val known = state.takeIf { it.heroes.isNotEmpty() }
            val feed = feedOf(usage, settings.disabledTools, now, zoneOffset(now), store.memory, known)
            control(settings, now)
            play(feed.usage, now)
            then(feed.usage, now)
            if (state.heroes.isNotEmpty()) {
                if (store.memory.mark == null) store.memory.mark = markOf(state, now)
                view = gameViewOf(state, feed.usage, now, content, view, zoneOffset(now))
            }
        }
    }

    /** 팝업을 연 때. 지난번에 본 뒤의 일을 [AppState.report]에 담음. */
    suspend fun looked() {
        val store = game ?: return
        val now = clock()
        store.update {
            if (state.heroes.isEmpty()) return@update
            val before = store.memory.mark
            val after = markOf(state, now)
            val next =
                before?.let { mark ->
                    reportOf(
                        mark,
                        after,
                        state.march.notes.filter { it.at > mark.at },
                        state.beasts.keys.count { it > mark.beast },
                    )
                }
            // 방금 본 화면을 다시 열면 앞의 내용을 그대로 둠.
            if (next != null || now - (before?.at ?: 0) > REPORT_KEPT_MILLIS) report = next
            store.memory.mark = after
        }
        mutableState.update { stateOf(it.settings, it) }
    }

    /** 첫 실행 안내에서 고른 캐릭터 만들기. 만들었으면 true. */
    suspend fun create(hero: NewHero): Boolean {
        val store = game ?: return false
        val usage = collected ?: return false
        val now = clock()
        val disabled = mutableState.value.settings.disabledTools
        var made = false
        store.update {
            val feed = feedOf(usage, disabled, now, zoneOffset(now), store.memory)
            made = hire(hero, feed, now, zoneOffset(now))
        }
        if (made) {
            growthStartedAt = now
            play()
            mutableState.update { stateOf(it.settings, it) }
        }
        return made
    }

    /** 게임 화면에서 고른 명령 적용. 장면도 같은 상태로 다시 만듦. */
    suspend fun send(command: GameCommand) {
        val store = game ?: return
        val now = clock()
        store.send(command.stamped(now, zoneOffset(now)))
        play()
        mutableState.update { stateOf(it.settings, it) }
    }

    /** 설정에서 켠 때에만 새 버전 확인. 얼마나 자주 물을지는 [Updates]가 정함. */
    suspend fun checkUpdate() {
        val updates = updates ?: return
        if (!mutableState.value.settings.checkUpdates) return
        offer = withContext(Dispatchers.IO) { updates.check(clock()) }
        mutableState.update { stateOf(it.settings, it) }
    }

    /** 사용자가 누른 설치. 설치 파일을 열면 [quit] 호출. */
    suspend fun installUpdate(quit: () -> Unit) {
        val updates = updates ?: return
        val wanted = offer ?: return
        if (!mutableState.value.settings.checkUpdates || installPhase == InstallPhase.Downloading) return
        show(InstallPhase.Downloading)
        val result = withContext(Dispatchers.IO) { updates.install(wanted) }
        when (result) {
            InstallResult.Opened -> quit()
            InstallResult.Failed -> show(InstallPhase.Failed)
            InstallResult.Mismatch -> show(InstallPhase.Mismatch)
            InstallResult.Unmarked -> show(InstallPhase.Unmarked)
        }
    }

    private fun show(phase: InstallPhase) {
        installPhase = phase
        mutableState.update { stateOf(it.settings, it) }
    }

    /** 상태줄에서 읽은 값을 지난 값과 합치고, 다시 켠 뒤에도 쓰도록 저장. */
    private fun merge(readings: List<LimitReading>): List<LimitReading> {
        val saved = mutableState.value.settings.claudeLimits
        val previous = saved.associateBy { it.id }
        val merged = readings.map { withFullAt(previous[it.id], mergeReading(previous[it.id], it)) }
        val kept = (previous + merged.associateBy { it.id }).values.toList()
        if (kept != saved) update { it.copy(claudeLimits = kept) }
        return merged
    }

    /** 취소할 때까지 60초마다 반복하는 [refresh]. */
    suspend fun run(pause: suspend (Long) -> Unit = { delay(it) }) {
        while (true) {
            refresh()
            pause(REFRESH_MILLIS)
        }
    }

    private fun stateOf(
        settings: AppSettings,
        previous: AppState?,
    ): AppState {
        val now = clock()
        val usage = collected?.without(settings.disabledTools)
        val loaded = assets
        // 설정의 고정과 출전은 저장하기 전에도 바로 보임.
        val played: GameState? =
            loaded?.let { content ->
                game?.state?.value?.let { GameScope(content, it).apply { control(settings, now) }.state }
            }
        val gameParty =
            played?.takeIf { it.heroes.isNotEmpty() }?.let { gameParty(it, usage, settings.disabledTools, now) }
        val party =
            gameParty ?: placeholderParty(
                pin = settings.leaderTool,
                enabled = Tool.entries.toSet() - settings.disabledTools,
                readings = usage?.limits.orEmpty(),
                stops = usage?.stops.orEmpty(),
                lastUsedAt = usage?.lastUsedAt.orEmpty(),
                now = now,
                presence = settings.presence,
                recentTokens = usage?.recentByTool.orEmpty(),
            )
        if (previous != null && previous.party.leader == null && party.leader != null) growthStartedAt = now
        val leading = party.leader ?: party.main

        fun actor(
            tool: Tool,
            choice: LimitChoice,
        ): ActorStatus {
            val specialAt = usage?.specialModelAt?.get(tool)
            return ActorStatus(
                health = healthOf(choice, tool, usage?.limits.orEmpty(), settings.thresholds, now),
                halo = specialAt != null && now - specialAt <= HALO_MILLIS,
            )
        }
        val input =
            ActivityInput(
                recentTokens = collected?.recentTokens ?: 0,
                usualPace = usualPace(collected?.activeBuckets.orEmpty()),
                lastUsedAt = collected?.lastUsedAt?.values?.maxOrNull(),
                inBossFight = false,
                growthStartedAt = growthStartedAt,
                now = now,
                retired = party.leader == null,
            )
        return AppState(
            settings,
            usage,
            actor(leading, settings.assignment.hero),
            actor(leading, settings.assignment.pet),
            activityOf(input, previous?.activity),
            claudeLink,
            party,
            refreshedAt,
            party.shown.filterNot { it == leading }.map { MemberStatus(it, actor(it, settings.assignment.hero)) },
            detected = setOf(Tool.Claude, Tool.Codex) + collected?.recorded().orEmpty(),
            sprites = if (loaded == null || played == null) emptyMap() else spritesOf(played, loaded),
            hires =
                if (loaded == null || played == null) {
                    emptyList()
                } else {
                    hiresOf(played, loaded, usage, settings.disabledTools, settings.text.locale.language)
                },
            saveTrouble = game?.trouble?.value,
            // 장면은 마지막 계산의 값, 화면이 읽는 상태는 지금의 설정까지 반영한 값.
            game =
                played
                    ?.takeIf { it.heroes.isNotEmpty() }
                    ?.let { state -> view?.copy(state = state, zoneOffset = zoneOffset(now)) },
            report = report,
            update = offer?.takeIf { settings.checkUpdates }?.let { UpdateState(it.version, installPhase) },
        )
    }
}

private fun localOffset(now: Long): Long =
    ZoneId
        .systemDefault()
        .rules
        .getOffset(Instant.ofEpochMilli(now))
        .totalSeconds * 1000L

private fun newest(readings: List<LimitReading>): List<LimitReading> =
    readings.groupBy { it.id }.values.map { same -> same.maxBy { it.readAt } }

private fun UsageSnapshot.recorded(): Set<Tool> = tokensByDay.keys + limits.map { it.id.tool } + stops.keys + unreadable

private fun UsageSnapshot.without(tools: Set<Tool>): UsageSnapshot =
    copy(
        limits = limits.filterNot { it.id.tool in tools },
        tokensByDay = tokensByDay - tools,
        recentByTool = recentByTool - tools,
        lastUsedAt = lastUsedAt - tools,
        specialModelAt = specialModelAt - tools,
        unreadable = unreadable - tools,
        stops = stops - tools,
    )
