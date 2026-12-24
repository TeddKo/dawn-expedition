package dawn.desktop.settings

import dawn.core.usage.AlertKind
import dawn.core.usage.Assignment
import dawn.core.usage.LimitReading
import dawn.core.usage.SentAlert
import dawn.core.usage.Thresholds
import dawn.core.usage.Tool
import dawn.desktop.game.Presence
import dawn.desktop.text.Language
import kotlinx.serialization.Serializable

/** 화면 밝기 설정. */
enum class ThemeSetting { System, Light, Dark }

/** 시각 표시 형식. */
enum class TimeFormat { Auto, TwelveHour, TwentyFourHour }

/** 사용량 화면의 탭. */
enum class UsageTab { Priority, All }

/** 상태바 숫자가 따르는 값. */
enum class NumberSource { Pet, Hero, Today, Off }

/** 사용량 화면 항목 하나의 표시 여부. 목록의 순서가 표시 순서. */
@Serializable
data class RowSetting(
    val id: String,
    val visible: Boolean,
)

/** 저장하는 설정. */
@Serializable
data class AppSettings(
    /** 원정대장으로 고정한 도구. null이면 자동. 예전의 `mainTool`은 자동으로 저장한 값이 섞여 있어 읽지 않음. */
    val leaderTool: Tool? = null,
    val presence: Map<Tool, Presence> = emptyMap(),
    val assignment: Assignment = Assignment(),
    val thresholds: Thresholds = Thresholds(),
    val rows: List<RowSetting> = emptyList(),
    val disabledTools: Set<Tool> = emptySet(),
    val toolNames: Map<Tool, String> = emptyMap(),
    /** 도구마다 기본 폴더 대신 읽을 기록 폴더. */
    val toolFolders: Map<Tool, String> = emptyMap(),
    val showUsed: Boolean = false,
    val exactResetTime: Boolean = false,
    val paceMarks: Boolean = false,
    val theme: ThemeSetting = ThemeSetting.System,
    val timeFormat: TimeFormat = TimeFormat.Auto,
    val defaultTab: UsageTab = UsageTab.Priority,
    val numberSource: NumberSource = NumberSource.Pet,
    val alerts: Set<AlertKind> = emptySet(),
    val sentAlerts: Set<SentAlert> = emptySet(),
    val claudeLimits: List<LimitReading> = emptyList(),
    val launchAtLogin: Boolean = false,
    val shortcut: String? = null,
    val hideWhileSharing: Boolean = false,
    val stillPicture: Boolean = false,
    val language: Language = Language.Auto,
    val checkUpdates: Boolean = true,
)
