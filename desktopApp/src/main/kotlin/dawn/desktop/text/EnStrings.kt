package dawn.desktop.text

import dawn.core.battle.DefeatCode
import dawn.core.game.NoteKind
import dawn.core.statusbar.Activity
import dawn.core.usage.AlertKind
import dawn.core.usage.LimitWindow
import dawn.desktop.game.Presence
import dawn.desktop.game.SaveTrouble
import dawn.desktop.settings.NumberSource
import dawn.desktop.settings.ThemeSetting
import dawn.desktop.settings.TimeFormat
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UnlinkResult
import java.util.Locale

private val units = listOf("d", "h", "m")

/** 영어 글. */
object EnStrings : Strings {
    private val regions by lazy { regionNames("en") }
    private val midBosses by lazy { bossNames("en", mid = true) }
    private val landBosses by lazy { bossNames("en", mid = false) }

    override val locale: Locale = Locale.US
    override val quest: QuestStrings = EnQuestStrings
    override val game: GameStrings = EnGameStrings
    override val appName = "Dawn Expedition"
    override val menuFont = "Segoe UI"

    override val refresh = "Refresh"
    override val settings = "Settings"
    override val quit = "Quit"
    override val back = "Back"
    override val undo = "Undo"
    override val done = "Done"

    override fun reorder(name: String) = "Reorder $name"

    override fun ratioOf(
        name: String,
        amount: String,
    ) = "$name amount $amount"

    override fun resetOf(
        name: String,
        time: String,
    ) = "$name reset $time"

    override val priorityTab = "Priority"
    override val allTab = "All"
    override val view = "View"
    override val copy = "Copy"
    override val more = "More"
    override val accounts = "Accounts"
    override val customize = "Customize"
    override val reading = "Reading usage logs"
    override val usageTitle = "Dawn Expedition usage"
    override val defaultAccount = "Default account"

    override fun limitAge(age: String) = "Limits: $age"

    override val record = "Logs"
    override val unreadableKept = "Unreadable, showing last values"
    override val unreadable = "Unreadable"
    override val noRecentRecord = "None in the last 31 days"
    override val tokens = "Tokens"
    override val today = "Today"
    override val week = "7 days"
    override val month = "30 days"

    override fun tokenCount(
        count: Long,
        shown: String,
    ) = if (count == 1L) "1 token" else "$shown tokens"

    override fun tokenRow(name: String) = "$name tokens"

    override fun limitOnlyWhenBlocked(tool: String) = "$tool logs have no remaining amount, only when you are blocked"

    override fun limitAfterUse(tool: String) = "Limits appear after you use $tool"

    override val limitAfterAnswer = "Limits appear after Claude Code replies"

    override fun limitLink(state: String) = "Limits: $state"

    override val connect = "Connect"
    override val check = "Check"
    override val allFine = "Plenty left everywhere"
    override val runningOut = "Running out"
    override val useItOrLoseIt = "Lots left before reset"
    override val usedUp = "Used up"
    override val needsCheck = "Needs attention"
    override val recordUnreadable = "Logs unreadable"

    override fun problem(
        name: String,
        reason: String,
    ) = "$name · $reason"

    override val limitStale = "Limits out of date"

    override val reset = "Reset"
    override val noValueAfterReset = "No new value since reset"

    override fun runsOut(time: String) = "Runs out in $time at this pace"

    override val claudeRefreshHelp = "Send a message in Claude Code and its status line reports new limits"

    override val underMinute = "under 1m"

    override fun duration(amounts: List<Pair<Int, Long>>) =
        amounts.joinToString(" ") { (unit, amount) -> "$amount${units[unit]}" }

    override fun activity(activity: Activity) =
        when (activity) {
            Activity.BossFight -> "Boss fight"
            Activity.Growth -> "Growing"
            Activity.Retired -> "Retired"
            Activity.Onslaught -> "Onslaught"
            Activity.Hunting -> "Hunting"
            Activity.Patrol -> "Patrol"
            Activity.Upkeep -> "Upkeep"
            Activity.Resting -> "Resting"
        }

    override fun doingNow(activity: Activity) = activity(activity)

    override val wornOut = "Worn out, resting"

    override fun speed(percent: Int) = "Expedition speed $percent%"

    override fun actingNamed(name: String) = "$name is acting captain"

    override val captain = "Captain"
    override val actingCaptain = "Acting captain"
    override val beast = "Beast"
    override val noNewValue = "no new value since reset"
    override val noLinkedLimit = "no linked limit"

    override fun energy(
        actor: String,
        source: String,
    ) = "$actor energy: $source"

    override val withinHour = "read within the hour"

    override fun oldHours(hours: Long) = "old value, ${hours}h ago"

    override fun oldDays(days: Long) = "old value, ${days}d ago"

    override fun staleAge(age: String) = "$age, out of date"

    override fun restPlace(window: LimitWindow) =
        if (window == LimitWindow.Weekly) "resting at the hot spring" else "resting at the infirmary"

    override fun backIn(time: String) = "back in $time"

    override val backWhenUsed = "back when you use it again"

    override val off = "Off"
    override val loading = "Reading"
    override val connected = "Connected"
    override val noRecord = "No logs"

    override fun link(status: LinkStatus) =
        when (status) {
            LinkStatus.Connected -> "Connected"
            LinkStatus.Broken -> "Link broken"
            LinkStatus.NotConnected -> "Not connected"
            LinkStatus.Unreadable -> "Status unknown"
        }

    override val refreshing = "Refreshing"

    override fun refreshIn(seconds: Long) = "Refresh in ${seconds}s"

    override val justUpdated = "Updated just now"

    override fun updatedAgo(time: String) = "Updated $time ago"

    override fun window(window: LimitWindow) =
        when (window) {
            LimitWindow.Session -> "5-hour"
            LimitWindow.Weekly -> "Weekly"
            LimitWindow.Monthly -> "Monthly"
        }

    override fun used(percent: Int) = "$percent% used"

    override fun left(percent: Int) = "$percent% left"

    override val noResetTime = "No reset time"

    override fun resetsIn(time: String) = "Resets in $time"

    override fun resetsAt(time: String) = "Resets $time"

    override fun timePattern(format: TimeFormat) = if (format == TimeFormat.TwentyFourHour) "HH:mm" else "h:mm a"

    override val datePattern = "EEE, MMM d,"

    override fun unlink(result: UnlinkResult): Pair<String, String>? =
        when (result) {
            UnlinkResult.Done -> {
                null
            }

            UnlinkResult.Edited -> {
                "Not disconnected: the status line command was changed" to
                    "In settings.json, set statusLine to the original value in dawn-statusline.json next to it, " +
                    "or delete it if there is none"
            }

            UnlinkResult.Unreadable -> {
                "Can't read settings.json" to "Fix the file format and try again"
            }

            UnlinkResult.NoRestoreData -> {
                "No record of the original status line" to "Edit or delete statusLine in settings.json yourself"
            }

            UnlinkResult.WriteFailed -> {
                "Couldn't change settings.json" to "Check file permissions and try again"
            }
        }

    override fun alert(
        kind: AlertKind,
        left: Int,
    ) = when (kind) {
        AlertKind.Warning -> "$left% left"
        AlertKind.Critical -> "Almost out · $left% left"
        AlertKind.BurningFast -> "At this pace it runs out before reset"
        AlertKind.UseItOrLoseIt -> "$left% still left before reset"
    }

    override fun petEnergy(
        name: String,
        percent: Int,
    ) = "$name energy $percent%"

    override fun todayTokens(millions: String) = "${millions}M tokens today"

    override val village = "Lantern Village"
    override val camp = "Camp"
    override val altar = "Starlight Altar"
    override val ward = "Infirmary"
    override val spring = "Starlight Hot Spring"

    override fun regionPath(region: Int) = regions[region]

    override fun bossRoom(region: Int) = "${regions[region]}, boss room"

    override fun midway(region: Int) = "${regions[region]}, midway"

    override fun deepIn(region: Int) = "${regions[region]}, depths"

    override fun bossName(
        region: Int,
        mid: Boolean,
    ) = (if (mid) midBosses else landBosses)[region]

    override fun sceneDoing(
        activity: Activity,
        boss: String,
    ) = when (activity) {
        Activity.BossFight -> "fighting $boss"
        Activity.Growth -> "growing"
        Activity.Retired, Activity.Resting -> "resting"
        Activity.Onslaught -> "onslaught"
        Activity.Hunting -> "hunting"
        Activity.Patrol -> "on patrol"
        Activity.Upkeep -> "upkeep"
    }

    override val sceneWorn = "worn out, resting"

    override fun scene(
        place: String,
        doing: String,
    ) = "$place: $doing"

    override val settingsTitle = "Settings"
    override val settingsTabs = listOf("General", "Display", "Alerts", "Advanced")
    override val settingsTabsName = "Settings sections"
    override val language = "Language"
    override val auto = "Auto"
    override val startGroup = "Startup"
    override val launchAtLogin = "Open at login"
    override val launchFailed = "Couldn't change it: check Login Items in system settings"
    override val firstTab = "Opening tab"
    override val shortcut = "Global shortcut"
    override val shortcutFailed = "Couldn't register: another app may use these keys"
    override val none = "None"
    override val lookGroup = "Appearance"
    override val theme = "Theme"

    override fun themeName(theme: ThemeSetting) =
        when (theme) {
            ThemeSetting.System -> "System"
            ThemeSetting.Light -> "Light"
            ThemeSetting.Dark -> "Dark"
        }

    override val timeFormat = "Time format"

    override fun timeFormatName(format: TimeFormat) =
        when (format) {
            TimeFormat.Auto -> "Auto"
            TimeFormat.TwelveHour -> "12-hour"
            TimeFormat.TwentyFourHour -> "24-hour"
        }

    override val usageGroup = "Usage"
    override val usageShown = "Show amount"
    override val usedWord = "Used"
    override val leftWord = "Left"
    override val resetTime = "Reset as"
    override val clockTime = "Clock time"
    override val remainingTime = "Time left"
    override val paceMarks = "Show pace marks"
    override val statusBarGroup = "Menu bar"
    override val statusNumber = "Menu bar number"

    override fun numberName(source: NumberSource) =
        when (source) {
            NumberSource.Pet -> "Beast energy"
            NumberSource.Hero -> "Captain energy"
            NumberSource.Today, NumberSource.Off -> "Off"
        }

    override val stillPicture = "Stop animation"
    override val thresholdGroup = "Thresholds"
    override val warningThreshold = "Warning at"
    override val criticalThreshold = "Critical at"
    override val alertGroup = "Notifications"

    override fun alertName(kind: AlertKind) =
        when (kind) {
            AlertKind.Warning -> "Limit warning"
            AlertKind.Critical -> "Limit critical"
            AlertKind.BurningFast -> "Burning too fast"
            AlertKind.UseItOrLoseIt -> "Unused before reset"
        }

    override val noPermission = "Notifications are not allowed"
    override val privacyGroup = "Privacy"
    override val hideWhileSharing = "Hide while screen sharing"

    override val characterGroup = "Characters"
    override val mainTool = "Main AI tool"

    override fun presenceName(presence: Presence) =
        when (presence) {
            Presence.Auto -> "Auto"
            Presence.Always -> "Always fights"
            Presence.Rest -> "Stays back"
        }

    override fun presenceOf(name: String) = "$name joins"

    override fun limitOf(actor: String) = "$actor limit"

    override val account = "Account"
    override val displayName = "Display name"

    override fun useTool(tool: String) = "Use $tool"

    override val shownItems = "Items to show"

    override fun nameOf(tool: String) = "$tool name"

    override val claudeLimit = "Claude limits"
    override val statusLine = "Status line"
    override val lastLimit = "Last limit"
    override val disconnectClaude = "Disconnect Claude limits"
    override val claudeUnreadable = "Can't read the Claude settings file"
    override val brokenScript = "Link broken: the saving script is missing"
    override val reconnect = "Reconnect"
    override val removeLink = "Remove link"
    override val connectClaude = "Connect Claude limits"
    override val consent =
        listOf(
            "This adds a limit-saving script to the status line in the Claude Code settings file (settings.json).",
            "Your current status line command keeps running. Your original status line setting is saved and restored when you disconnect.",
            "Only usage percentages and reset times are saved.",
        )
    override val agree = "Agree and connect"
    override val cancel = "Cancel"
    override val connectFailed = "Couldn't connect"

    override val hireFirst = "Create your captain and your first pet will hatch"

    override fun hireMore(tool: String) = "A companion slot is open for $tool"

    override val hireStart = "Create"
    override val guideTitles = listOf("Name", "Gender", "Look", "Class", "Trait", "First egg")
    override val guideHints =
        listOf(
            "What the expedition will call you",
            "No effect on stats. You can change it any time",
            "No effect on stats. You can change it any time",
            "You can change it once a day for free",
            "Pick one of three",
            "The pet that hatches stays with this character for good",
        )
    override val heroName = "Name"
    override val defaultHeroName = "Dawn"
    override val next = "Next"
    override val hatch = "Start with this egg"
    override val genders = listOf("Female", "Male", "Undisclosed")

    override fun lookName(number: Int) = "Look $number"

    override val sinceLast = "Since you last looked"

    override fun reportGold(amount: String) = "gold +$amount"

    override fun reportStages(count: Int) = "stages +$count"

    override fun reportEggs(count: Int) = "eggs $count"

    override fun reportCaptures(count: Int) = "captures $count"

    override fun reportJobs(count: Int) = "job changes $count"

    override fun reportBosses(count: Int) = "bosses $count"

    override fun noteText(
        kind: NoteKind,
        value: Long,
    ) = when (kind) {
        NoteKind.Stage -> "Cleared stage $value"
        NoteKind.Boss -> "Boss defeated at stage $value"
        NoteKind.Defeat -> "Lost to the boss at stage $value"
        NoteKind.Difficulty -> "A new difficulty is open"
        NoteKind.Tower -> "Star Tower floor $value"
        NoteKind.Labyrinth -> "Labyrinth cleared $value " + if (value == 1L) "time" else "times"
        NoteKind.Abyss -> "Abyss depth $value"
        NoteKind.Land -> "New lands conquered: $value"
    }

    override fun defeatText(code: DefeatCode) =
        when (code) {
            DefeatCode.BossHealed -> "The boss kept healing. Try a beast that burns"
            DefeatCode.BigSkill -> "A big boss skill broke the party. Interrupt it with a bind or a slow"
            DefeatCode.TimeUp -> "Time ran out. Raise your attack"
            DefeatCode.Element -> "Bad element match. Try a beast of another element"
            DefeatCode.NoHealer -> "No healer. Add a healing role"
            DefeatCode.Weak -> "Not strong enough yet. The party tries again after growing"
        }

    override fun saveTrouble(trouble: SaveTrouble) =
        when (trouble) {
            SaveTrouble.Newer -> "Your expedition was saved by a newer version and was left closed. Please update"
            SaveTrouble.Unreadable -> "The expedition save cannot be read and was left untouched"
            SaveTrouble.Recovered -> "The save was damaged and restored from a backup. The damaged file was kept"
            SaveTrouble.Lost -> "The save was damaged, so a new one was started. The damaged file was kept"
        }

    override val updateGroup = "Updates"
    override val checkUpdates = "Check for new versions"
    override val checkUpdatesHelp = "Asks GitHub once a day. No usage data is sent."

    override fun newVersion(version: String) = "New version $version"

    override val installUpdate = "Download and install"
    override val installHelp = "Checks the installer, opens it and quits the app."
    override val downloading = "Downloading"
    override val updateFailed = "Couldn't download"
    override val updateMismatch = "Not opened: the file doesn't match the release SHA-256"
    override val updateUnmarked = "Not opened: couldn't mark the file as downloaded. Opened the release page instead"
    override val logFolder = "Log folder"
    override val otherFolder = "Full path of another folder"
    override val useFolder = "Read this folder"
    override val defaultFolder = "Use the default folder"
    override val folderRefused = "Enter the full path of an existing folder, not the whole home folder or drive"
}
