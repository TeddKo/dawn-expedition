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

private val units = listOf("日", "時間", "分")

/** 일본어 글. */
object JaStrings : Strings {
    private val regions by lazy { regionNames("ja") }
    private val midBosses by lazy { bossNames("ja", mid = true) }
    private val landBosses by lazy { bossNames("ja", mid = false) }

    override val locale: Locale = Locale.JAPAN
    override val quest: QuestStrings = JaQuestStrings
    override val game: GameStrings = JaGameStrings
    override val appName = "暁の遠征隊"
    override val menuFont = "Meiryo"

    override val refresh = "更新"
    override val settings = "設定"
    override val quit = "終了"
    override val back = "戻る"
    override val undo = "元に戻す"
    override val done = "完了"

    override fun reorder(name: String) = "${name}の並べ替え"

    override fun ratioOf(
        name: String,
        amount: String,
    ) = "$name 割合 $amount"

    override fun resetOf(
        name: String,
        time: String,
    ) = "$name リセット $time"

    override val priorityTab = "注目"
    override val allTab = "すべて"
    override val view = "表示"
    override val copy = "コピー"
    override val more = "その他"
    override val accounts = "アカウント"
    override val customize = "カスタマイズ"
    override val reading = "利用記録を読み込んでいます"
    override val usageTitle = "暁の遠征隊 使用量"
    override val defaultAccount = "標準アカウント"

    override fun limitAge(age: String) = "上限: $age"

    override val record = "記録"
    override val unreadableKept = "読み取れません。前回の値を表示"
    override val unreadable = "読み取れません"
    override val noRecentRecord = "直近31日の記録なし"
    override val tokens = "トークン"
    override val today = "今日"
    override val week = "7日間"
    override val month = "30日間"

    override fun tokenCount(
        count: Long,
        shown: String,
    ) = "$shown トークン"

    override fun tokenRow(name: String) = "$name トークン"

    override fun limitOnlyWhenBlocked(tool: String) = "${tool}の記録には残量がなく、制限されたときだけ分かります"

    override fun limitAfterUse(tool: String) = "${tool}を使うと上限が表示されます"

    override val limitAfterAnswer = "Claude Codeが応答すると上限が表示されます"

    override fun limitLink(state: String) = "上限: $state"

    override val connect = "連携"
    override val check = "確認"
    override val allFine = "どれも余裕があります"
    override val runningOut = "まもなく不足"
    override val useItOrLoseIt = "リセット前に多く残っています"
    override val usedUp = "使い切り"
    override val needsCheck = "確認が必要"
    override val recordUnreadable = "記録を読み取れません"

    override fun problem(
        name: String,
        reason: String,
    ) = "$name $reason"

    override val limitStale = "上限の値が古くなっています"

    override val reset = "リセット済み"
    override val noValueAfterReset = "リセット後の新しい値なし"

    override fun runsOut(time: String) = "このペースだと${time}で使い切ります"

    override val claudeRefreshHelp = "Claude Codeでメッセージを送ると、ステータスラインが新しい上限を送ります"

    override val underMinute = "1分未満"

    override fun duration(amounts: List<Pair<Int, Long>>) =
        amounts.joinToString("") { (unit, amount) -> "$amount${units[unit]}" }

    override fun activity(activity: Activity) =
        when (activity) {
            Activity.BossFight -> "ボス戦"
            Activity.Growth -> "成長"
            Activity.Retired -> "リタイア"
            Activity.Onslaught -> "猛攻"
            Activity.Hunting -> "狩り"
            Activity.Patrol -> "巡回"
            Activity.Upkeep -> "整備"
            Activity.Resting -> "休憩"
        }

    override fun doingNow(activity: Activity) = "${activity(activity)}中"

    override val wornOut = "気力が尽きて休んでいます"

    override fun speed(percent: Int) = "遠征速度 $percent%"

    override fun actingNamed(name: String) = "${name}が隊長代理"

    override val captain = "遠征隊長"
    override val actingCaptain = "隊長代理"
    override val beast = "幻獣"
    override val noNewValue = "リセット後の新しい値なし"
    override val noLinkedLimit = "連携した上限なし"

    override fun energy(
        actor: String,
        source: String,
    ) = "${actor}の気力: $source"

    override val withinHour = "1時間以内の値"

    override fun oldHours(hours: Long) = "${hours}時間前の古い値"

    override fun oldDays(days: Long) = "${days}日前の古い値"

    override fun staleAge(age: String) = "$age、古い値"

    override fun restPlace(window: LimitWindow) = if (window == LimitWindow.Weekly) "温泉で休養中" else "療養中"

    override fun backIn(time: String) = "${time}後に復帰"

    override val backWhenUsed = "次に使うと復帰"

    override val off = "オフ"
    override val loading = "読み込み中"
    override val connected = "連携済み"
    override val noRecord = "記録なし"

    override fun link(status: LinkStatus) =
        when (status) {
            LinkStatus.Connected -> "連携済み"
            LinkStatus.Broken -> "連携が壊れています"
            LinkStatus.NotConnected -> "未連携"
            LinkStatus.Unreadable -> "状態不明"
        }

    override val refreshing = "更新中"

    override fun refreshIn(seconds: Long) = "${seconds}秒後に更新"

    override val justUpdated = "たった今更新"

    override fun updatedAgo(time: String) = "${time}前に更新"

    override fun window(window: LimitWindow) =
        when (window) {
            LimitWindow.Session -> "5時間"
            LimitWindow.Weekly -> "週間"
            LimitWindow.Monthly -> "月間"
        }

    override fun used(percent: Int) = "使用 $percent%"

    override fun left(percent: Int) = "残り $percent%"

    override val noResetTime = "リセット時刻なし"

    override fun resetsIn(time: String) = "${time}後にリセット"

    override fun resetsAt(time: String) = "${time}にリセット"

    override fun timePattern(format: TimeFormat) =
        when (format) {
            TimeFormat.TwelveHour -> "a h:mm"
            TimeFormat.Auto, TimeFormat.TwentyFourHour -> "H:mm"
        }

    override val datePattern = "M月d日(E)"

    override fun unlink(result: UnlinkResult): Pair<String, String>? =
        when (result) {
            UnlinkResult.Done -> {
                null
            }

            UnlinkResult.Edited -> {
                "ステータスラインのコマンドが変更されたため解除しませんでした" to
                    "settings.jsonのstatusLineを隣のdawn-statusline.jsonのoriginalの値に戻してください。値がなければ削除します"
            }

            UnlinkResult.Unreadable -> {
                "settings.jsonを読み取れません" to "ファイル形式を直してから、もう一度お試しください"
            }

            UnlinkResult.NoRestoreData -> {
                "元のステータスラインの記録がありません" to "settings.jsonのstatusLineを直接編集するか削除してください"
            }

            UnlinkResult.WriteFailed -> {
                "settings.jsonを変更できませんでした" to "ファイルの権限を確認して、もう一度お試しください"
            }
        }

    override fun alert(
        kind: AlertKind,
        left: Int,
    ) = when (kind) {
        AlertKind.Warning -> "残り $left%"
        AlertKind.Critical -> "まもなく使い切り · 残り $left%"
        AlertKind.BurningFast -> "このペースだとリセット前に使い切ります"
        AlertKind.UseItOrLoseIt -> "リセット前に $left% 残っています"
    }

    override fun petEnergy(
        name: String,
        percent: Int,
    ) = "$name 気力 $percent%"

    override fun todayTokens(millions: String) = "今日 ${millions}M トークン"

    override val village = "灯りの村"
    override val camp = "野営地"
    override val altar = "星明かりの祭壇"
    override val ward = "療養所"
    override val spring = "星明かりの温泉"

    override fun regionPath(region: Int) = "${regions[region]}の道"

    override fun bossRoom(region: Int) = "${regions[region]}のボスの間"

    override fun midway(region: Int) = "${regions[region]}の中腹"

    override fun deepIn(region: Int) = "${regions[region]}の奥地"

    override fun bossName(
        region: Int,
        mid: Boolean,
    ) = (if (mid) midBosses else landBosses)[region]

    override fun sceneDoing(
        activity: Activity,
        boss: String,
    ) = when (activity) {
        Activity.BossFight -> "${boss}と戦闘"
        Activity.Growth -> "成長"
        Activity.Retired, Activity.Resting -> "休憩"
        Activity.Onslaught -> "猛攻"
        Activity.Hunting -> "狩り"
        Activity.Patrol -> "巡回"
        Activity.Upkeep -> "整備"
    }

    override val sceneWorn = "気力が尽きて休憩"

    override fun scene(
        place: String,
        doing: String,
    ) = "${place}で${doing}中"

    override val settingsTitle = "設定"
    override val settingsTabs = listOf("一般", "表示", "通知", "詳細")
    override val settingsTabsName = "設定の分類"
    override val language = "言語"
    override val auto = "自動"
    override val startGroup = "起動"
    override val launchAtLogin = "ログイン時に起動"
    override val launchFailed = "変更できませんでした。システム設定のログイン項目を確認してください"
    override val firstTab = "最初に開くタブ"
    override val shortcut = "ショートカットキー"
    override val shortcutFailed = "登録できませんでした。ほかのアプリが使っていないか確認してください"
    override val none = "なし"
    override val lookGroup = "外観"
    override val theme = "テーマ"

    override fun themeName(theme: ThemeSetting) =
        when (theme) {
            ThemeSetting.System -> "システムに合わせる"
            ThemeSetting.Light -> "ライト"
            ThemeSetting.Dark -> "ダーク"
        }

    override val timeFormat = "時刻の形式"

    override fun timeFormatName(format: TimeFormat) =
        when (format) {
            TimeFormat.Auto -> "自動"
            TimeFormat.TwelveHour -> "12時間"
            TimeFormat.TwentyFourHour -> "24時間"
        }

    override val usageGroup = "使用量"
    override val usageShown = "使用量の表示"
    override val usedWord = "使用"
    override val leftWord = "残り"
    override val resetTime = "リセット表示"
    override val clockTime = "時刻"
    override val remainingTime = "残り時間"
    override val paceMarks = "使用ペースを表示"
    override val statusBarGroup = "ステータスバー"
    override val statusNumber = "ステータスバーの数値"

    override fun numberName(source: NumberSource) =
        when (source) {
            NumberSource.Pet -> "幻獣の気力"
            NumberSource.Hero -> "遠征隊長の気力"
            NumberSource.Today, NumberSource.Off -> "表示しない"
        }

    override val stillPicture = "動きを止める"
    override val thresholdGroup = "基準"
    override val warningThreshold = "警告の基準"
    override val criticalThreshold = "危険の基準"
    override val alertGroup = "通知"

    override fun alertName(kind: AlertKind) =
        when (kind) {
            AlertKind.Warning -> "上限の警告"
            AlertKind.Critical -> "上限の危険"
            AlertKind.BurningFast -> "消費が速すぎる"
            AlertKind.UseItOrLoseIt -> "リセット前の未使用"
        }

    override val noPermission = "通知が許可されていません"
    override val privacyGroup = "プライバシー"
    override val hideWhileSharing = "画面共有中は隠す"

    override val characterGroup = "キャラクター"
    override val mainTool = "メインAIツール"

    override fun presenceName(presence: Presence) =
        when (presence) {
            Presence.Auto -> "自動"
            Presence.Always -> "常に出撃"
            Presence.Rest -> "休ませる"
        }

    override fun presenceOf(name: String) = "${name}の出撃"

    override fun limitOf(actor: String) = "${actor}の上限"

    override val account = "アカウント"
    override val displayName = "表示名"

    override fun useTool(tool: String) = "${tool}を使う"

    override val shownItems = "表示する項目"

    override fun nameOf(tool: String) = "${tool}の名前"

    override val claudeLimit = "Claudeの上限"
    override val statusLine = "ステータスライン"
    override val lastLimit = "最後の上限"
    override val disconnectClaude = "Claudeの上限の連携を解除"
    override val claudeUnreadable = "Claudeの設定ファイルを読み取れません"
    override val brokenScript = "保存スクリプトがないため連携が壊れています"
    override val reconnect = "再連携"
    override val removeLink = "連携を削除"
    override val connectClaude = "Claudeの上限を連携"
    override val consent =
        listOf(
            "Claude Codeの設定ファイル(settings.json)のステータスラインに、上限を保存するスクリプトを追加します。",
            "今のステータスラインのコマンドはそのまま実行されます。元のステータスライン設定は控えておき、連携を解除すると元に戻します。",
            "保存するのは使用率とリセット時刻だけです。",
        )
    override val agree = "同意して連携"
    override val cancel = "キャンセル"
    override val connectFailed = "連携できませんでした"

    override val hireFirst = "遠征隊長をつくると最初の幻獣が卵からかえります"

    override fun hireMore(tool: String) = "${tool}の遠征隊員の枠が開きました"

    override val hireStart = "つくる"
    override val guideTitles = listOf("名前", "性別", "見た目", "職業", "特性", "最初の卵")
    override val guideHints =
        listOf(
            "遠征隊で呼ばれる名前",
            "能力には影響せず、いつでも変えられます",
            "能力には影響せず、いつでも変えられます",
            "1日1回まで無料で変えられます",
            "3つから1つ",
            "生まれた幻獣はこのキャラクターのメイン幻獣になり、変えられません",
        )
    override val heroName = "名前"
    override val defaultHeroName = "アカツキ"
    override val next = "次へ"
    override val hatch = "この卵で始める"
    override val genders = listOf("女性", "男性", "非公開")

    override fun lookName(number: Int) = "見た目 $number"

    override val sinceLast = "前回から"

    override fun reportGold(amount: String) = "ゴールド +$amount"

    override fun reportStages(count: Int) = "ステージ +$count"

    override fun reportEggs(count: Int) = "卵 $count"

    override fun reportCaptures(count: Int) = "捕獲 $count"

    override fun reportJobs(count: Int) = "転職 $count"

    override fun reportBosses(count: Int) = "ボス $count"

    override fun noteText(
        kind: NoteKind,
        value: Long,
    ) = when (kind) {
        NoteKind.Stage -> "ステージ${value}突破"
        NoteKind.Boss -> "ステージ${value}のボスを撃破"
        NoteKind.Defeat -> "ステージ${value}のボスに敗北"
        NoteKind.Difficulty -> "次の難易度が開放"
        NoteKind.Tower -> "星の塔 ${value}階"
        NoteKind.Labyrinth -> "迷宮を${value}回踏破"
        NoteKind.Abyss -> "深淵 ${value}層"
        NoteKind.Land -> "新しい地を$value か所制覇"
    }

    override fun defeatText(code: DefeatCode) =
        when (code) {
            DefeatCode.BossHealed -> "ボスの回復を止められず。火傷を与える幻獣を入れよう"
            DefeatCode.BigSkill -> "ボスの大技で全滅。拘束や減速で中断させよう"
            DefeatCode.TimeUp -> "時間切れ。攻撃を伸ばそう"
            DefeatCode.Element -> "属性が不利。別の属性の幻獣を入れよう"
            DefeatCode.NoHealer -> "回復役がいない。癒やし役を入れよう"
            DefeatCode.Weak -> "力不足。成長したら再挑戦する"
        }

    override fun saveTrouble(trouble: SaveTrouble) =
        when (trouble) {
            SaveTrouble.Newer -> "新しいバージョンで保存された遠征隊のため開きません。アプリを更新してください"
            SaveTrouble.Unreadable -> "遠征隊のセーブを読めないため、そのままにしています"
            SaveTrouble.Recovered -> "セーブが壊れていたためバックアップから戻しました。壊れたファイルは残しています"
            SaveTrouble.Lost -> "セーブが壊れていたため最初から始めました。壊れたファイルは残しています"
        }

    override val updateGroup = "アップデート"
    override val checkUpdates = "新しいバージョンを確認"
    override val checkUpdatesHelp = "1日に1回GitHubに問い合わせます。使用記録は送りません。"

    override fun newVersion(version: String) = "新しいバージョン $version"

    override val installUpdate = "ダウンロードしてインストール"
    override val installHelp = "インストーラーを確認して開き、アプリを終了します。"
    override val downloading = "ダウンロード中"
    override val updateFailed = "ダウンロードできませんでした"
    override val updateMismatch = "リリースのSHA-256と一致しないため開きませんでした"
    override val updateUnmarked = "ダウンロードの印を付けられないため開かず、リリースページを開きました"
    override val logFolder = "ログフォルダ"
    override val otherFolder = "別のフォルダのフルパス"
    override val useFolder = "このフォルダを読む"
    override val defaultFolder = "既定のフォルダを読む"
    override val folderRefused = "存在するフォルダのフルパスを入力してください。ホームフォルダ全体やドライブ全体は選べません"
}
