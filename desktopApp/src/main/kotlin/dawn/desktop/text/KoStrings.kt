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
import dawn.desktop.statusbar.bossArtOf
import dawn.desktop.statusbar.enemyNameOf
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UnlinkResult
import java.util.Locale

private val paths = listOf("숲길", "협곡길", "화산길", "왕도 길", "성채 길", "밤의 성 길")
private val regions = listOf("숲", "협곡", "화산", "왕도", "성채", "밤의 성")
private val units = listOf("일", "시간", "분")

/** 한국어 글. */
object KoStrings : Strings {
    override val locale: Locale = Locale.KOREA
    override val quest: QuestStrings = KoQuestStrings
    override val game: GameStrings = KoGameStrings
    override val appName = "새벽 원정대"
    override val menuFont = "Malgun Gothic"

    override val refresh = "새로 고침"
    override val settings = "설정"
    override val quit = "종료"
    override val back = "뒤로"
    override val undo = "되돌리기"
    override val done = "완료"

    override fun reorder(name: String) = "$name 순서"

    override fun ratioOf(
        name: String,
        amount: String,
    ) = "$name 비율 $amount"

    override fun resetOf(
        name: String,
        time: String,
    ) = "$name 리셋 $time"

    override val priorityTab = "먼저 볼 것"
    override val allTab = "전체"
    override val view = "보기"
    override val copy = "복사"
    override val more = "더 보기"
    override val accounts = "계정"
    override val customize = "Customize"
    override val reading = "사용 기록을 읽는 중"
    override val usageTitle = "새벽 원정대 사용량"
    override val defaultAccount = "기본 계정"

    override fun limitAge(age: String) = "한도 $age"

    override val record = "기록"
    override val unreadableKept = "읽을 수 없음, 마지막으로 읽은 값"
    override val unreadable = "읽을 수 없음"
    override val noRecentRecord = "최근 31일 기록 없음"
    override val tokens = "토큰"
    override val today = "오늘"
    override val week = "7일"
    override val month = "30일"

    override fun tokenCount(
        count: Long,
        shown: String,
    ) = "$shown 토큰"

    override fun tokenRow(name: String) = "$name 토큰"

    override fun limitOnlyWhenBlocked(tool: String) = "$tool 기록에는 남은 양이 없어 막힌 때만 알 수 있음"

    override fun limitAfterUse(tool: String) = "${tool}를 사용하면 한도가 표시됨"

    override val limitAfterAnswer = "Claude Code가 응답하면 한도가 표시됨"

    override fun limitLink(state: String) = "한도 $state"

    override val connect = "연결"
    override val check = "확인"
    override val allFine = "모두 여유 있음"
    override val runningOut = "곧 떨어짐"
    override val useItOrLoseIt = "리셋 전에 많이 남음"
    override val usedUp = "다 씀"
    override val needsCheck = "확인 필요"
    override val recordUnreadable = "기록을 읽을 수 없음"

    override fun problem(
        name: String,
        reason: String,
    ) = "$name $reason"

    override val limitStale = "한도가 오래된 값"

    override val reset = "리셋됨"
    override val noValueAfterReset = "리셋 뒤 새 값 없음"

    override fun runsOut(time: String) = "이 속도면 $time 뒤 소진"

    override val claudeRefreshHelp = "Claude Code에서 메시지를 보내면 상태줄이 새 한도를 보냄"

    override val underMinute = "1분 미만"

    override fun duration(amounts: List<Pair<Int, Long>>) =
        amounts.joinToString(" ") { (unit, amount) -> "$amount${units[unit]}" }

    override fun activity(activity: Activity) =
        when (activity) {
            Activity.BossFight -> "보스전"
            Activity.Growth -> "성장"
            Activity.Retired -> "리타이어"
            Activity.Onslaught -> "맹공"
            Activity.Hunting -> "사냥"
            Activity.Patrol -> "순찰"
            Activity.Upkeep -> "정비"
            Activity.Resting -> "휴식"
        }

    override fun doingNow(activity: Activity) = "${activity(activity)} 중"

    override val wornOut = "기력이 다해 쉬는 중"

    override fun speed(percent: Int) = "원정 속도 $percent%"

    override fun actingNamed(name: String) = "$name 임시 원정대장"

    override val captain = "원정대장"
    override val actingCaptain = "임시 원정대장"
    override val beast = "환수"
    override val noNewValue = "리셋 뒤 새 값 없음"
    override val noLinkedLimit = "연결한 한도 없음"

    override fun energy(
        actor: String,
        source: String,
    ) = "$actor 기력: $source"

    override val withinHour = "1시간 안의 값"

    override fun oldHours(hours: Long) = "${hours}시간 전의 오래된 값"

    override fun oldDays(days: Long) = "${days}일 전의 오래된 값"

    override fun staleAge(age: String) = "$age, 오래된 값"

    override fun restPlace(window: LimitWindow) = if (window == LimitWindow.Weekly) "온천에서 쉬는 중" else "요양 중"

    override fun backIn(time: String) = "$time 뒤 복귀"

    override val backWhenUsed = "다시 쓰면 복귀"

    override val off = "꺼짐"
    override val loading = "읽는 중"
    override val connected = "연결됨"
    override val noRecord = "기록 없음"

    override fun link(status: LinkStatus) =
        when (status) {
            LinkStatus.Connected -> "연결됨"
            LinkStatus.Broken -> "연결 깨짐"
            LinkStatus.NotConnected -> "연결 안 됨"
            LinkStatus.Unreadable -> "상태를 알 수 없음"
        }

    override val refreshing = "갱신 중"

    override fun refreshIn(seconds: Long) = "${seconds}초 뒤 갱신"

    override val justUpdated = "방금 갱신"

    override fun updatedAgo(time: String) = "갱신 $time 전"

    override fun window(window: LimitWindow) =
        when (window) {
            LimitWindow.Session -> "5시간"
            LimitWindow.Weekly -> "주간"
            LimitWindow.Monthly -> "월간"
        }

    override fun used(percent: Int) = "사용 $percent%"

    override fun left(percent: Int) = "남음 $percent%"

    override val noResetTime = "리셋 시각 없음"

    override fun resetsIn(time: String) = "$time 뒤 리셋"

    override fun resetsAt(time: String) = "$time 리셋"

    override fun timePattern(format: TimeFormat) = if (format == TimeFormat.TwentyFourHour) "HH:mm" else "a h:mm"

    override val datePattern = "M월 d일 (E)"

    override fun unlink(result: UnlinkResult): Pair<String, String>? =
        when (result) {
            UnlinkResult.Done -> {
                null
            }

            UnlinkResult.Edited -> {
                "상태줄 명령이 바뀌어 해제하지 않음" to
                    "settings.json의 statusLine을 옆 파일 dawn-statusline.json의 original 값으로 바꾸기, 값이 없으면 삭제"
            }

            UnlinkResult.Unreadable -> {
                "settings.json을 읽을 수 없음" to "파일 형식을 고친 뒤 다시 시도"
            }

            UnlinkResult.NoRestoreData -> {
                "원래 상태줄 기록이 없음" to "settings.json의 statusLine 항목을 직접 고치거나 삭제"
            }

            UnlinkResult.WriteFailed -> {
                "settings.json을 바꾸지 못함" to "파일 권한을 확인한 뒤 다시 시도"
            }
        }

    override fun alert(
        kind: AlertKind,
        left: Int,
    ) = when (kind) {
        AlertKind.Warning -> "남음 $left%"
        AlertKind.Critical -> "곧 바닥남 · 남음 $left%"
        AlertKind.BurningFast -> "이 속도면 리셋 전에 소진"
        AlertKind.UseItOrLoseIt -> "리셋 전에 $left% 남음"
    }

    override fun petEnergy(
        name: String,
        percent: Int,
    ) = "$name 기력 $percent%"

    override fun todayTokens(millions: String) = "오늘 ${millions}M 토큰"

    override val village = "등불 마을"
    override val camp = "야영지"
    override val altar = "별빛 제단"
    override val ward = "요양소"
    override val spring = "별빛 온천"

    override fun regionPath(region: Int) = paths[region]

    override fun bossRoom(region: Int) = "${regions[region]} 보스 방"

    override fun midway(region: Int) = "${regions[region]} 중턱"

    override fun deepIn(region: Int) = "${regions[region]} 깊은 곳"

    override fun bossName(
        region: Int,
        mid: Boolean,
    ) = enemyNameOf(bossArtOf(region, mid)).orEmpty()

    override fun sceneDoing(
        activity: Activity,
        boss: String,
    ) = when (activity) {
        Activity.BossFight -> "$boss 상대"
        Activity.Growth -> "성장하는"
        Activity.Retired, Activity.Resting -> "쉬는"
        Activity.Onslaught -> "맹공"
        Activity.Hunting -> "사냥"
        Activity.Patrol -> "순찰"
        Activity.Upkeep -> "정비"
    }

    override val sceneWorn = "기력이 다해 쉬는"

    override fun scene(
        place: String,
        doing: String,
    ) = "${place}에서 $doing 중"

    override val settingsTitle = "설정"
    override val settingsTabs = listOf("일반", "표시", "알림", "고급")
    override val settingsTabsName = "설정 갈래"
    override val language = "언어"
    override val auto = "자동"
    override val startGroup = "시작"
    override val launchAtLogin = "로그인할 때 실행"
    override val launchFailed = "로그인 실행을 바꾸지 못함: 시스템 설정의 로그인 항목을 확인"
    override val firstTab = "처음 열 탭"
    override val shortcut = "전역 단축키"
    override val shortcutFailed = "단축키를 등록하지 못함: 다른 앱이 쓰는 키인지 확인"
    override val none = "없음"
    override val lookGroup = "모양"
    override val theme = "테마"

    override fun themeName(theme: ThemeSetting) =
        when (theme) {
            ThemeSetting.System -> "시스템 따름"
            ThemeSetting.Light -> "밝게"
            ThemeSetting.Dark -> "어둡게"
        }

    override val timeFormat = "시간 형식"

    override fun timeFormatName(format: TimeFormat) =
        when (format) {
            TimeFormat.Auto -> "자동"
            TimeFormat.TwelveHour -> "12시간"
            TimeFormat.TwentyFourHour -> "24시간"
        }

    override val usageGroup = "사용량"
    override val usageShown = "사용량 표시"
    override val usedWord = "사용"
    override val leftWord = "남음"
    override val resetTime = "리셋 시간"
    override val clockTime = "시각"
    override val remainingTime = "남은 시간"
    override val paceMarks = "사용 속도 표시"
    override val statusBarGroup = "상태바"
    override val statusNumber = "상태바 숫자"

    override fun numberName(source: NumberSource) =
        when (source) {
            NumberSource.Pet -> "환수 기력"
            NumberSource.Hero -> "원정대장 기력"
            NumberSource.Today, NumberSource.Off -> "끄기"
        }

    override val stillPicture = "움직임 멈추기"
    override val thresholdGroup = "기준"
    override val warningThreshold = "경고 기준"
    override val criticalThreshold = "위험 기준"
    override val alertGroup = "알림"

    override fun alertName(kind: AlertKind) =
        when (kind) {
            AlertKind.Warning -> "한도 경고"
            AlertKind.Critical -> "한도 위험"
            AlertKind.BurningFast -> "너무 빠른 소모"
            AlertKind.UseItOrLoseIt -> "리셋 전 미사용"
        }

    override val noPermission = "알림 권한이 없음"
    override val privacyGroup = "개인정보"
    override val hideWhileSharing = "화면 공유 중 숨기기"

    override val characterGroup = "캐릭터"
    override val mainTool = "메인 AI 도구"

    override fun presenceName(presence: Presence) =
        when (presence) {
            Presence.Auto -> "자동"
            Presence.Always -> "항상 출전"
            Presence.Rest -> "쉬기"
        }

    override fun presenceOf(name: String) = "$name 출전"

    override fun limitOf(actor: String) = "$actor 한도"

    override val account = "계정"
    override val displayName = "표시 이름"

    override fun useTool(tool: String) = "$tool 사용"

    override val shownItems = "표시할 항목"

    override fun nameOf(tool: String) = "$tool 이름"

    override val claudeLimit = "Claude 한도"
    override val statusLine = "상태줄"
    override val lastLimit = "마지막 한도"
    override val disconnectClaude = "Claude 한도 연결 해제"
    override val claudeUnreadable = "Claude 설정 파일을 읽을 수 없음"
    override val brokenScript = "저장 스크립트가 없어 연결이 깨짐"
    override val reconnect = "다시 연결"
    override val removeLink = "연결 제거"
    override val connectClaude = "Claude 한도 연결"
    override val consent =
        listOf(
            "Claude Code 설정 파일(settings.json)의 상태줄에 한도 저장 스크립트를 끼웁니다.",
            "기존 상태줄 명령은 그대로 이어서 실행합니다. 원래 상태줄 설정은 따로 적어 두고 연결을 해제하면 되돌립니다.",
            "저장하는 값은 사용률과 리셋 시각뿐입니다.",
        )
    override val agree = "동의하고 연결"
    override val cancel = "취소"
    override val connectFailed = "연결하지 못함"

    override val hireFirst = "원정대장을 만들면 첫 환수가 알에서 깨어남"

    override fun hireMore(tool: String) = "$tool 원정대원 자리가 열림"

    override val hireStart = "만들기"
    override val guideTitles = listOf("이름", "성별", "모습", "직업", "특성", "첫 알")
    override val guideHints =
        listOf(
            "원정대에서 불릴 이름",
            "능력에는 영향이 없고 언제든 바꿀 수 있음",
            "능력에는 영향이 없고 언제든 바꿀 수 있음",
            "하루 한 번 무료로 바꿀 수 있음",
            "셋 중 하나",
            "태어난 환수는 이 캐릭터의 메인 환수가 되고 바꿀 수 없음",
        )
    override val heroName = "이름"
    override val defaultHeroName = "새벽"
    override val next = "다음"
    override val hatch = "이 알로 시작"
    override val genders = listOf("여성", "남성", "밝히지 않음")

    override fun lookName(number: Int) = "모습 $number"

    override val sinceLast = "지난번 이후"

    override fun reportGold(amount: String) = "골드 +$amount"

    override fun reportStages(count: Int) = "스테이지 +$count"

    override fun reportEggs(count: Int) = "알 $count"

    override fun reportCaptures(count: Int) = "포획 $count"

    override fun reportJobs(count: Int) = "전직 $count"

    override fun reportBosses(count: Int) = "보스 $count"

    override fun noteText(
        kind: NoteKind,
        value: Long,
    ) = when (kind) {
        NoteKind.Stage -> "${value}스테이지 돌파"
        NoteKind.Boss -> "보스 격파 · ${value}스테이지"
        NoteKind.Defeat -> "${value}스테이지 보스에게 패배"
        NoteKind.Difficulty -> "다음 난이도가 열림"
        NoteKind.Tower -> "별의 탑 ${value}층"
        NoteKind.Labyrinth -> "미궁 ${value}번째 통과"
        NoteKind.Abyss -> "심연 ${value}층"
        NoteKind.Land -> "새 땅 ${value}곳 정복"
    }

    override fun defeatText(code: DefeatCode) =
        when (code) {
            DefeatCode.BossHealed -> "보스의 회복을 못 막음. 화상 기술을 가진 환수를 넣어 보세요"
            DefeatCode.BigSkill -> "보스의 큰 기술에 무너짐. 묶거나 늦추는 기술로 끊어 보세요"
            DefeatCode.TimeUp -> "시간이 다 됨. 공격을 더 키워 보세요"
            DefeatCode.Element -> "속성이 불리함. 다른 속성의 환수를 넣어 보세요"
            DefeatCode.NoHealer -> "회복이 없음. 치유 역할을 넣어 보세요"
            DefeatCode.Weak -> "힘이 모자람. 더 자라면 다시 도전함"
        }

    override fun saveTrouble(trouble: SaveTrouble) =
        when (trouble) {
            SaveTrouble.Newer -> "더 새 버전의 앱이 저장한 원정대라 열지 않음. 앱을 업데이트해 주세요"
            SaveTrouble.Unreadable -> "원정대 저장 파일을 읽을 수 없어 건드리지 않음"
            SaveTrouble.Recovered -> "저장 파일이 깨져 백업에서 되돌림. 깨진 파일은 남겨 둠"
            SaveTrouble.Lost -> "저장 파일이 깨져 새로 시작함. 깨진 파일은 남겨 둠"
        }

    override val updateGroup = "업데이트"
    override val checkUpdates = "새 버전 확인"
    override val checkUpdatesHelp = "하루에 한 번 GitHub에 묻습니다. 사용 기록은 보내지 않습니다."

    override fun newVersion(version: String) = "새 버전 $version"

    override val installUpdate = "내려받아 설치"
    override val installHelp = "설치 파일을 확인해 열고 앱을 끝냅니다."
    override val downloading = "내려받는 중"
    override val updateFailed = "내려받지 못함"
    override val updateMismatch = "파일이 릴리스의 SHA-256과 달라 열지 않음"
    override val updateUnmarked = "파일에 내려받은 파일 표시를 달 수 없어 열지 않고 릴리스 페이지를 엶"
    override val logFolder = "기록 폴더"
    override val otherFolder = "다른 폴더의 전체 경로"
    override val useFolder = "이 폴더 읽기"
    override val defaultFolder = "기본 폴더 읽기"
    override val folderRefused = "있는 폴더의 전체 경로를 적어 주세요. 홈 폴더와 드라이브 전체는 고를 수 없어요"
}
