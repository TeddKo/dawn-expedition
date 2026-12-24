package dawn.desktop.text

import androidx.compose.runtime.staticCompositionLocalOf
import dawn.core.battle.DefeatCode
import dawn.core.game.NoteKind
import dawn.core.statusbar.Activity
import dawn.core.usage.AlertKind
import dawn.core.usage.LimitWindow
import dawn.desktop.game.Presence
import dawn.desktop.game.SaveTrouble
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.NumberSource
import dawn.desktop.settings.ThemeSetting
import dawn.desktop.settings.TimeFormat
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UnlinkResult
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/** 화면 언어 설정. `Auto`는 운영체제 언어를 따르고 셋 중에 없으면 영어. */
@Serializable
enum class Language { Auto, Korean, English, Japanese }

/**
 * 화면에 쓰는 모든 글.
 *
 * 글을 더할 때는 여기와 [KoStrings], [EnStrings], [JaStrings]에 한 곳씩 더함.
 */
interface Strings {
    val locale: Locale

    /** 게임 화면의 글. */
    val game: GameStrings

    /** 원정과 모험 화면의 글. */
    val quest: QuestStrings
    val appName: String
    val menuFont: String

    val refresh: String
    val settings: String
    val quit: String
    val back: String
    val undo: String
    val done: String

    fun reorder(name: String): String

    fun ratioOf(
        name: String,
        amount: String,
    ): String

    fun resetOf(
        name: String,
        time: String,
    ): String

    val priorityTab: String
    val allTab: String
    val view: String
    val copy: String
    val more: String
    val accounts: String
    val customize: String
    val reading: String
    val usageTitle: String
    val defaultAccount: String

    fun limitAge(age: String): String

    val record: String
    val unreadableKept: String
    val unreadable: String
    val noRecentRecord: String
    val tokens: String
    val today: String
    val week: String
    val month: String

    fun tokenCount(
        count: Long,
        shown: String,
    ): String

    fun tokenRow(name: String): String

    fun limitOnlyWhenBlocked(tool: String): String

    fun limitAfterUse(tool: String): String

    val limitAfterAnswer: String

    fun limitLink(state: String): String

    val hireFirst: String

    fun hireMore(tool: String): String

    val hireStart: String

    /** 첫 실행 안내의 여섯 쪽 제목. 이름, 성별, 모습, 직업, 특성, 첫 알. */
    val guideTitles: List<String>

    /** 쪽마다의 설명. 순서는 [guideTitles]. */
    val guideHints: List<String>
    val heroName: String
    val defaultHeroName: String
    val next: String
    val hatch: String
    val genders: List<String>

    fun lookName(number: Int): String

    val sinceLast: String

    fun reportGold(amount: String): String

    fun reportStages(count: Int): String

    fun reportEggs(count: Int): String

    fun reportCaptures(count: Int): String

    fun reportJobs(count: Int): String

    fun reportBosses(count: Int): String

    fun noteText(
        kind: NoteKind,
        value: Long,
    ): String

    fun defeatText(code: DefeatCode): String

    fun saveTrouble(trouble: SaveTrouble): String

    val connect: String
    val check: String
    val allFine: String
    val runningOut: String
    val useItOrLoseIt: String
    val usedUp: String
    val needsCheck: String
    val recordUnreadable: String

    fun problem(
        name: String,
        reason: String,
    ): String

    val limitStale: String

    val reset: String
    val noValueAfterReset: String

    fun runsOut(time: String): String

    val claudeRefreshHelp: String

    val underMinute: String

    fun duration(amounts: List<Pair<Int, Long>>): String

    fun activity(activity: Activity): String

    fun doingNow(activity: Activity): String

    val wornOut: String

    fun speed(percent: Int): String

    fun actingNamed(name: String): String

    val captain: String
    val actingCaptain: String
    val beast: String
    val noNewValue: String
    val noLinkedLimit: String

    fun energy(
        actor: String,
        source: String,
    ): String

    val withinHour: String

    fun oldHours(hours: Long): String

    fun oldDays(days: Long): String

    fun staleAge(age: String): String

    fun restPlace(window: LimitWindow): String

    fun backIn(time: String): String

    val backWhenUsed: String

    val off: String
    val loading: String
    val connected: String
    val noRecord: String

    fun link(status: LinkStatus): String

    val refreshing: String

    fun refreshIn(seconds: Long): String

    val justUpdated: String

    fun updatedAgo(time: String): String

    fun window(window: LimitWindow): String

    fun used(percent: Int): String

    fun left(percent: Int): String

    val noResetTime: String

    fun resetsIn(time: String): String

    fun resetsAt(time: String): String

    /** [format]의 시각 모양. */
    fun timePattern(format: TimeFormat): String

    val datePattern: String

    fun unlink(result: UnlinkResult): Pair<String, String>?

    fun alert(
        kind: AlertKind,
        left: Int,
    ): String

    fun petEnergy(
        name: String,
        percent: Int,
    ): String

    fun todayTokens(millions: String): String

    val village: String
    val camp: String
    val altar: String
    val ward: String
    val spring: String

    /** [region]은 지역 순서. */
    fun regionPath(region: Int): String

    fun bossRoom(region: Int): String

    fun midway(region: Int): String

    fun deepIn(region: Int): String

    /** [region]번째 땅의 중간 보스나 땅 보스 이름. */
    fun bossName(
        region: Int,
        mid: Boolean,
    ): String

    /** [boss]는 보스전에서만 씀. */
    fun sceneDoing(
        activity: Activity,
        boss: String,
    ): String

    val sceneWorn: String

    fun scene(
        place: String,
        doing: String,
    ): String

    val settingsTitle: String
    val settingsTabs: List<String>
    val settingsTabsName: String
    val language: String
    val auto: String
    val startGroup: String
    val launchAtLogin: String
    val launchFailed: String
    val firstTab: String
    val shortcut: String
    val shortcutFailed: String
    val none: String
    val lookGroup: String
    val theme: String

    fun themeName(theme: ThemeSetting): String

    val timeFormat: String

    fun timeFormatName(format: TimeFormat): String

    val usageGroup: String
    val usageShown: String
    val usedWord: String
    val leftWord: String
    val resetTime: String
    val clockTime: String
    val remainingTime: String
    val paceMarks: String
    val statusBarGroup: String
    val statusNumber: String

    fun numberName(source: NumberSource): String

    val stillPicture: String
    val thresholdGroup: String
    val warningThreshold: String
    val criticalThreshold: String
    val alertGroup: String

    fun alertName(kind: AlertKind): String

    val noPermission: String
    val privacyGroup: String
    val hideWhileSharing: String

    val characterGroup: String
    val mainTool: String

    fun presenceName(presence: Presence): String

    fun presenceOf(name: String): String

    fun limitOf(actor: String): String

    val account: String
    val displayName: String

    fun useTool(tool: String): String

    val shownItems: String

    fun nameOf(tool: String): String

    val claudeLimit: String
    val statusLine: String
    val lastLimit: String
    val disconnectClaude: String
    val claudeUnreadable: String
    val brokenScript: String
    val reconnect: String
    val removeLink: String
    val connectClaude: String
    val consent: List<String>
    val agree: String
    val cancel: String
    val connectFailed: String

    val updateGroup: String
    val checkUpdates: String
    val checkUpdatesHelp: String

    fun newVersion(version: String): String

    val installUpdate: String
    val installHelp: String
    val downloading: String
    val updateFailed: String
    val updateMismatch: String
    val updateUnmarked: String
    val logFolder: String
    val otherFolder: String
    val useFolder: String
    val defaultFolder: String
    val folderRefused: String
}

/** 설정의 언어에 맞는 글. */
fun stringsOf(
    language: Language,
    system: Locale = Locale.getDefault(),
): Strings =
    when (language) {
        Language.Korean -> {
            KoStrings
        }

        Language.English -> {
            EnStrings
        }

        Language.Japanese -> {
            JaStrings
        }

        Language.Auto -> {
            when (system.language) {
                "ko" -> KoStrings
                "ja" -> JaStrings
                else -> EnStrings
            }
        }
    }

/** 이 설정의 언어로 된 글. */
val AppSettings.text: Strings get() = stringsOf(language)

/** 상태를 받지 않는 컴포넌트가 읽는 글. */
val LocalStrings = staticCompositionLocalOf<Strings> { KoStrings }

/** 지역 순서대로의 지역 이름 원문. 번역은 `assets/i18n`의 `term.region.*`. */
private val regionKeys = listOf("속삭이는 숲", "수정 협곡", "잿빛 화산", "가라앉은 왕도", "서리 성채", "밤의 성")

/** `assets/i18n`에서 읽은 [code] 언어의 지역 이름. */
internal fun regionNames(code: String) = contentNames(code, regionKeys.map { "term.region.$it" })

/** 지역 순서대로의 중간 보스나 땅 보스 이름. */
internal fun bossNames(
    code: String,
    mid: Boolean,
) = contentNames(code, regionKeys.indices.map { "boss.${if (mid) "mid" else "land"}.$it.name" })

private val nameMark = Regex("""\{@(\w+)\}""")

/** [keys]의 글. `{@이름}` 표시는 같은 파일의 이름으로 바꿈. */
private fun contentNames(
    code: String,
    keys: List<String>,
): List<String> {
    val resource = checkNotNull(Strings::class.java.getResource("/i18n/$code.json")) { "번역 파일 없음: $code" }
    val root = Json.parseToJsonElement(resource.readText()).jsonObject
    val texts = root.getValue("text").jsonObject
    val names = root.getValue("names").jsonObject
    return keys.map { key ->
        nameMark.replace(texts.getValue(key).jsonPrimitive.content) {
            names.getValue(it.groupValues[1]).jsonPrimitive.content
        }
    }
}
