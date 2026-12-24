package dawn.desktop.text

import dawn.core.battle.Blessing
import dawn.core.game.Achievement
import dawn.core.game.Dungeon
import dawn.core.game.Front

/** 원정 앞을 막은 까닭의 코드. */
enum class Blocker { NoFighters, NoTickets, AutoOff, LostBoss, WaitingBoss, Stuck, Throne, LowOdds }

/** 원정, 모험 화면과 드물게 쓰는 작업 화면의 글. */
interface QuestStrings {
    val expedition: String
    val adventure: String
    val sections: String
    val map: String
    val difficulties: List<String>
    val lands: List<String>
    val fronts: List<String>
    val blockers: List<String>
    val ticketSource: String
    val challenge: String
    val challengeNow: String
    val autoBoss: String
    val autoBossNote: String
    val rematches: String
    val rematch: String
    val noRematches: String
    val rematchNote: String
    val lastFight: String
    val noFight: String
    val won: String
    val lost: String

    val tower: String
    val dungeons: String
    val labyrinth: String
    val throne: String
    val abyss: String
    val newLands: String
    val records: String
    val achievements: String
    val titles: String
    val noTitles: String
    val towerNote: String

    /** 배너를 읽어 줄 때 아직 열리지 않은 곳 뒤에 붙이는 말. */
    val locked: String

    /** 탑의 층 줄을 읽어 주는 글. 지금 층과 다음 유물 층. */
    fun towerStrip(
        floor: Int,
        relic: Int?,
    ): String

    val towerLocked: String
    val dungeonNames: List<String>
    val dungeonRewards: List<String>
    val dungeonNote: String
    val dungeonLocked: String
    val favourite: String
    val clearNow: String
    val cleared: String
    val notCleared: String
    val labyrinthNote: String
    val labyrinthLocked: String
    val blessings: String
    val blessingNames: List<String>
    val blessingEffects: List<String>
    val throneNote: String
    val throneLocked: String
    val abyssNote: String
    val abyssLocked: String
    val landsNote: String
    val landsLocked: String
    val rumors: String
    val legends: String
    val achievementNames: List<String>
    val achievementGoals: List<String>
    val achieved: String
    val notYet: String

    val rename: String
    val newName: String

    fun nameCount(
        have: Int,
        limit: Int,
    ): String

    val apply: String
    val again: String
    val irreversible: String
    val onceNote: String
    val confirmChoice: String
    val soldTitle: String
    val buyBackNote: String
    val shop: String
    val shopNote: String
    val merchant: String
    val noOffers: String
    val tokenCraft: String
    val noTokens: String
    val boss: String
    val part: String
    val quality: String
    val refine: String
    val refineNote: String
    val workTools: String
    val workToolsNote: String
    val job: String
    val customSplit: String
    val splitNote: String
    val autoPlacement: String

    val collection: String

    fun bosses(count: Int): String

    fun achievedCount(
        have: Int,
        all: Int,
    ): String

    fun mapSpoken(
        difficulty: String,
        land: String,
        cleared: Int,
    ): String

    fun generatedLand(number: String): String

    fun collected(
        have: Int,
        all: Int,
    ): String

    fun tokens(count: Int): String

    fun stageOf(
        land: String,
        step: Int,
    ): String

    fun stars(count: Int): String

    fun gates(count: Int): String

    fun ticketsOf(
        have: Int,
        max: Int,
    ): String

    fun floor(floor: Int): String

    fun relics(count: Int): String

    fun keysOf(
        have: Int,
        max: Int,
    ): String

    fun chargesOf(
        have: Int,
        max: Int,
    ): String

    fun passes(count: Int): String

    fun depth(depth: Int): String

    fun landStep(
        step: Int,
        all: Int,
    ): String

    fun more(left: Int): String

    fun buy(tier: Int): String

    fun craft(tier: Int): String

    fun refineCount(count: Int): String

    fun leftOver(percent: Int): String

    fun landTitle(name: String): String

    fun roomTitle(floor: Int): String

    fun abyssTitle(depth: Int): String

    fun front(front: Front) = fronts[front.ordinal]

    /** [Blocker.LowOdds]는 어림한 승률 [percent]를 함께 적음. */
    fun blocker(
        blocker: Blocker,
        percent: Int? = null,
    ) = if (blocker == Blocker.LowOdds) lowOdds(percent ?: 0) else blockers[blocker.ordinal]

    fun lowOdds(percent: Int): String

    fun dungeon(dungeon: Dungeon) = dungeonNames[dungeon.ordinal]

    fun blessing(blessing: Blessing) = "${blessingNames[blessing.ordinal]} · ${blessingEffects[blessing.ordinal]}"

    fun achievement(achievement: Achievement) = achievementNames[achievement.ordinal]
}

internal object KoQuestStrings : QuestStrings {
    override fun lowOdds(percent: Int) = "지역 보스 앞. 이길 가능성이 낮아 아직 도전하지 않음 (어림한 승률 $percent%)"

    override fun bosses(count: Int) = "이긴 보스 ${count}명"

    override fun achievedCount(
        have: Int,
        all: Int,
    ) = "달성 $have/$all"

    override fun mapSpoken(
        difficulty: String,
        land: String,
        cleared: Int,
    ) = "여섯 땅, $difficulty. 지금 $land, 지역 보스를 이긴 땅 ${cleared}곳"

    override val collection = "도감"

    override fun generatedLand(number: String) = "새 땅 $number"

    override fun collected(
        have: Int,
        all: Int,
    ) = "$have/${all}종"

    override fun tokens(count: Int) = "증표 ${count}개"

    override val expedition = "원정"
    override val adventure = "모험"
    override val sections = "원정과 모험"
    override val map = "여섯 땅"
    override val difficulties = listOf("쉬움", "보통", "어려움", "지옥")
    override val lands = listOf("숲", "협곡", "화산", "왕도", "성채", "밤의 성")
    override val fronts = listOf("원정길", "지역 보스", "밤의 왕좌", "별의 탑", "미궁", "던전", "심연", "새 땅")
    override val blockers =
        listOf(
            "싸울 캐릭터가 없어 멈춤. 팀에서 출전을 켜거나 한도가 돌아오기를 기다려 보세요",
            "지역 보스 앞인데 도전권이 없음. 별빛을 더 모으거나 주간 한도가 리셋되면 생김",
            "지역 보스 앞. 자동 도전이 꺼져 있으니 직접 도전해 보세요",
            "지역 보스에게 진 뒤. 팀이 더 강해지면 다시 자동으로 도전함",
            "지역 보스 앞. 이길 가능성이 충분해지면 자동으로 도전함",
            "이 스테이지에서 진 뒤. 팀이 더 강해지면 다시 싸움",
            "밤의 왕좌가 열림. 관문은 자동으로 도전함",
        )
    override val ticketSource = "도전권은 별빛을 모으거나 주간 한도가 리셋될 때 생김"
    override val challenge = "지역 보스 직접 도전"
    override val challengeNow = "도전"
    override val autoBoss = "지역 보스 자동 도전"
    override val autoBossNote = "이길 가능성이 충분할 때만 도전권을 씀"
    override val rematches = "보스 다시 잡기"
    override val rematch = "다시 싸우기"
    override val noRematches = "아직 이긴 보스가 없음"
    override val rematchNote = "이기면 그 보스의 증표를 하나 받음. 져도 도전권은 씀"
    override val lastFight = "마지막 전투 다시 보기"
    override val noFight = "아직 치른 전투가 없음"
    override val won = "승리"
    override val lost = "패배"
    override val tower = "별의 탑"
    override val dungeons = "던전"
    override val labyrinth = "심연의 미궁"
    override val throne = "밤의 왕좌"
    override val abyss = "심연"
    override val newLands = "새 땅"
    override val records = "업적과 칭호"
    override val achievements = "업적"
    override val titles = "모은 칭호"
    override val noTitles = "아직 없음"
    override val towerNote = "이길 수 있는 층까지 한 시간마다 저절로 오름"
    override val locked = "잠김"

    override fun towerStrip(
        floor: Int,
        relic: Int?,
    ) = "지금 ${floor}층" + (relic?.let { ", 다음 유물은 ${it}층" } ?: "")

    override val towerLocked = "첫 중간보스를 지나면 열림"
    override val dungeonNames = listOf("황금 던전", "대장간 던전", "서고 던전")
    override val dungeonRewards = listOf("골드", "강화석과 장비", "스킬 책")
    override val dungeonNote =
        "못 이긴 던전은 저절로 도전함. 열쇠가 넘치면 좋아하는 던전(못 이겼으면 이긴 던전)에 저절로 씀"
    override val dungeonLocked = "첫 지역 보스를 이기면 열림"
    override val favourite = "좋아하는 던전"
    override val clearNow = "바로 완료"
    override val cleared = "이긴 던전"
    override val notCleared = "아직 못 이김"
    override val labyrinthNote =
        "입장은 일주일에 하나씩 쌓이고 저절로 들어감. 갈림길에서는 첫 번째 축복을 고름"
    override val labyrinthLocked = "둘째 지역 보스를 이기면 열림"
    override val blessings = "나올 수 있는 축복"
    override val blessingNames = listOf("무력", "활기", "자비", "수호", "맹독", "부활", "번짐", "폭발", "메아리")
    override val blessingEffects =
        listOf(
            "공격 +15%",
            "체력 +15%",
            "회복 +25%",
            "시작할 때 보호막",
            "지속 피해 +25%",
            "환수가 한 번 일어남",
            "화상이 번짐",
            "보호막이 깨지며 피해",
            "첫 기술을 두 번 씀",
        )
    override val throneNote = "관문 셋을 저절로 도전함. 셋째를 이기면 다음 난이도가 열림"
    override val throneLocked = "여섯 땅의 별을 모두 모으면 열림"
    override val abyssNote = "이길 수 있는 만큼 저절로 내려감. 다섯 층마다 장비"
    override val abyssLocked = "지옥의 밤의 왕좌를 이기면 열림"
    override val landsNote = "한 시간에 한 칸씩 저절로 나아감"
    override val landsLocked = "쉬움의 밤의 왕좌를 이기면 소문이 돎"
    override val rumors = "소문"
    override val legends = "전설"
    override val achievementNames =
        listOf(
            "첫 중간보스",
            "첫 지역 보스",
            "쉬움 정복",
            "보통 정복",
            "어려움 정복",
            "지옥 정복",
            "탑 30층",
            "탑 100층",
            "환수 10",
            "환수 40",
            "첫 포획",
            "마물 12종",
            "마물 48종",
            "큰 마을",
            "첫 전설",
            "미궁 10회",
            "심연 10층",
            "새 땅",
            "노련한 대장",
        )
    override val achievementGoals =
        listOf(
            "10스테이지 통과",
            "20스테이지 통과",
            "쉬움의 왕좌",
            "보통의 왕좌",
            "어려움의 왕좌",
            "지옥의 왕좌",
            "별의 탑 30층",
            "별의 탑 100층",
            "환수 10종",
            "환수 40종",
            "마물 한 마리",
            "마물 12종",
            "마물 48종",
            "시설을 모두 10단계",
            "전설 장비를 가짐",
            "미궁 통과 10번",
            "심연 10층",
            "새 땅 한 곳 정복",
            "캐릭터 경험치 10만",
        )
    override val achieved = "달성"
    override val notYet = "미달성"
    override val rename = "이름 바꾸기"
    override val newName = "새 이름"

    override fun nameCount(
        have: Int,
        limit: Int,
    ) = "$have/${limit}자. 넘는 글자는 빠짐"

    override val apply = "바꾸기"
    override val again = "한 번 더"
    override val irreversible = "되돌릴 수 없음. 한 번 더 누르면 실행"
    override val onceNote = "고른 뒤에는 한 번만 바꿀 수 있음"
    override val confirmChoice = "바꿀 기회는 한 번뿐. 한 번 더 누르면 정함"
    override val soldTitle = "팔았음"
    override val buyBackNote = "받은 값에 되살 수 있음"
    override val shop = "상점과 제작"
    override val shopNote = "상점의 물건은 사흘마다 바뀜"
    override val merchant = "떠돌이 상인"
    override val noOffers = "남은 물건이 없음"
    override val tokenCraft = "증표로 만들기"
    override val noTokens = "아직 증표가 없음"
    override val boss = "보스"
    override val part = "부위"
    override val quality = "등급"
    override val refine = "강화석 정제"
    override val refineNote = "광석으로 강화석을 만듦"
    override val workTools = "작업 도구"
    override val workToolsNote = "만든 도구는 마물의 자세한 화면에서 끼움"
    override val job = "일"
    override val customSplit = "비율 직접 정하기"
    override val splitNote = "남는 비율의 골드는 모아 둠"
    override val autoPlacement = "마물은 저절로 배치됨. 일을 맡길 마물만 고정"

    override fun stageOf(
        land: String,
        step: Int,
    ) = "$land ${step}스테이지"

    override fun stars(count: Int) = "★".repeat(count) + "☆".repeat((6 - count).coerceAtLeast(0))

    override fun gates(count: Int) = "관문 $count/3"

    override fun ticketsOf(
        have: Int,
        max: Int,
    ) = "도전권 $have/$max"

    override fun floor(floor: Int) = "$floor/100층"

    override fun relics(count: Int) = "유물 ${count}개"

    override fun keysOf(
        have: Int,
        max: Int,
    ) = "열쇠 $have/$max"

    override fun chargesOf(
        have: Int,
        max: Int,
    ) = "입장 $have/$max"

    override fun passes(count: Int) = "통과 ${count}번"

    override fun depth(depth: Int) = "${depth}층"

    override fun landStep(
        step: Int,
        all: Int,
    ) = "$step/${all}칸"

    override fun more(left: Int) = "더 보기 (${left}개)"

    override fun buy(tier: Int) = "${tier}단계 사기"

    override fun craft(tier: Int) = "${tier}단계 만들기"

    override fun refineCount(count: Int) = "강화석 ${count}개"

    override fun leftOver(percent: Int) = "남겨 모으는 비율 $percent%"

    override fun landTitle(name: String) = "${name}의 해방자"

    override fun roomTitle(floor: Int) = "${floor}층의 비밀"

    override fun abyssTitle(depth: Int) = "심연 ${depth}층"
}

internal object EnQuestStrings : QuestStrings {
    override fun lowOdds(percent: Int) = "At the land boss. Not tried yet, the odds are low (about $percent%)"

    override fun bosses(count: Int) = "Bosses beaten: $count"

    override fun achievedCount(
        have: Int,
        all: Int,
    ) = "Done $have of $all"

    override fun mapSpoken(
        difficulty: String,
        land: String,
        cleared: Int,
    ) = "Six lands, $difficulty. Now in $land, $cleared land " + (if (cleared == 1) "boss" else "bosses") + " beaten"

    override val collection = "Dex"

    override fun generatedLand(number: String) = "New land $number"

    override fun collected(
        have: Int,
        all: Int,
    ) = "$have of $all"

    override fun tokens(count: Int) = "Tokens $count"

    override val expedition = "Quest"
    override val adventure = "Adventure"
    override val sections = "Quest and adventure"
    override val map = "Six lands"
    override val difficulties = listOf("Easy", "Normal", "Hard", "Hell")
    override val lands = listOf("Forest", "Canyon", "Volcano", "Capital", "Citadel", "Night")
    override val fronts =
        listOf("Road", "Land boss", "Night throne", "Star tower", "Labyrinth", "Dungeon", "Abyss", "New land")
    override val blockers =
        listOf(
            "Nobody can fight. Let someone join in Team, or wait for a limit to reset",
            "At the land boss with no ticket. Gather more starlight or wait for a weekly reset",
            "At the land boss. Automatic attempts are off, so try by hand",
            "Lost to the land boss. It is tried again once the team is stronger",
            "At the land boss. It is tried when the odds are good enough",
            "Lost this stage. The team tries again once it is stronger",
            "The night throne is open. Its gates are tried on their own",
        )
    override val ticketSource = "Tickets come from starlight and from weekly limit resets"
    override val challenge = "Fight the land boss now"
    override val challengeNow = "Fight"
    override val autoBoss = "Fight land bosses automatically"
    override val autoBossNote = "A ticket is used only when the odds are good"
    override val rematches = "Boss rematches"
    override val rematch = "Fight again"
    override val noRematches = "No boss beaten yet"
    override val rematchNote = "A win gives one token of that boss. The ticket is used either way"
    override val lastFight = "Replay of the last battle"
    override val noFight = "No battle yet"
    override val won = "Won"
    override val lost = "Lost"
    override val tower = "Star tower"
    override val dungeons = "Dungeons"
    override val labyrinth = "Labyrinth"
    override val throne = "Night throne"
    override val abyss = "Abyss"
    override val newLands = "New lands"
    override val records = "Achievements and titles"
    override val achievements = "Achievements"
    override val titles = "Titles held"
    override val noTitles = "None yet"
    override val towerNote = "Climbs on its own every hour, as far as the team can win"
    override val locked = "Locked"

    override fun towerStrip(
        floor: Int,
        relic: Int?,
    ) = "Now on floor $floor" + (relic?.let { ", next relic on floor $it" } ?: "")

    override val towerLocked = "Opens past the first mid-boss"
    override val dungeonNames = listOf("Gold dungeon", "Forge dungeon", "Library dungeon")
    override val dungeonRewards = listOf("Gold", "Stones and gear", "Skill books")
    override val dungeonNote =
        "Unbeaten dungeons are tried on their own. Spare keys go to your favourite, or else a beaten one"
    override val dungeonLocked = "Opens after the first land boss"
    override val favourite = "Favourite dungeon"
    override val clearNow = "Clear now"
    override val cleared = "Beaten"
    override val notCleared = "Not beaten yet"
    override val labyrinthNote = "One entry a week, entered on its own. At a fork the first blessing is taken"
    override val labyrinthLocked = "Opens after the second land boss"
    override val blessings = "Possible blessings"
    override val blessingNames =
        listOf("Might", "Vigor", "Mercy", "Ward", "Venom", "Revival", "Spread", "Burst", "Echo")
    override val blessingEffects =
        listOf(
            "attack +15%",
            "health +15%",
            "healing +25%",
            "a shield at the start",
            "damage over time +25%",
            "beasts rise once",
            "burns spread",
            "broken shields hurt",
            "first skill twice",
        )
    override val throneNote = "Three gates, tried on their own. Beating the third opens the next difficulty"
    override val throneLocked = "Opens with all six land stars"
    override val abyssNote = "Goes down on its own as far as the team can. Gear every five floors"
    override val abyssLocked = "Opens after the Hell night throne"
    override val landsNote = "Advances one step an hour on its own"
    override val landsLocked = "Rumours start after the Easy night throne"
    override val rumors = "Rumours"
    override val legends = "Legends"
    override val achievementNames =
        listOf(
            "First mid-boss",
            "First land boss",
            "Easy done",
            "Normal done",
            "Hard done",
            "Hell done",
            "Tower 30",
            "Tower 100",
            "10 beasts",
            "40 beasts",
            "First catch",
            "12 monsters",
            "48 monsters",
            "Great village",
            "First legend",
            "10 labyrinths",
            "Abyss 10",
            "New land",
            "Veteran",
        )
    override val achievementGoals =
        listOf(
            "Clear stage 10",
            "Clear stage 20",
            "Easy throne",
            "Normal throne",
            "Hard throne",
            "Hell throne",
            "Tower floor 30",
            "Tower floor 100",
            "10 kinds of beast",
            "40 kinds of beast",
            "Catch one monster",
            "12 kinds of monster",
            "48 kinds of monster",
            "Every building at level 10",
            "Own legendary gear",
            "Clear 10 labyrinths",
            "Abyss floor 10",
            "Free one new land",
            "100,000 experience on one hero",
        )
    override val achieved = "Done"
    override val notYet = "Not yet"
    override val rename = "Rename"
    override val newName = "New name"

    override fun nameCount(
        have: Int,
        limit: Int,
    ) = "$have/$limit characters. Anything past the limit is dropped"

    override val apply = "Change"
    override val again = "Once more"
    override val irreversible = "Cannot be undone. Press again to do it"
    override val onceNote = "Once chosen, it can be changed only once"
    override val confirmChoice = "Only one change is allowed. Press again to set it"
    override val soldTitle = "Sold"
    override val buyBackNote = "You can buy it back for the same price"
    override val shop = "Shop and crafting"
    override val shopNote = "Shop stock changes every three days"
    override val merchant = "Travelling merchant"
    override val noOffers = "Nothing left to buy"
    override val tokenCraft = "Craft with boss tokens"
    override val noTokens = "No boss tokens yet"
    override val boss = "Boss"
    override val part = "Slot"
    override val quality = "Grade"
    override val refine = "Refine stones"
    override val refineNote = "Turns ore into stones"
    override val workTools = "Work tools"
    override val workToolsNote = "Fit a tool from the monster's own page"
    override val job = "Job"
    override val customSplit = "Set the shares"
    override val splitNote = "Gold outside the shares is kept"
    override val autoPlacement = "Monsters are placed on their own. Pin one only if you want to"

    override fun stageOf(
        land: String,
        step: Int,
    ) = "$land, stage $step"

    override fun stars(count: Int) = KoQuestStrings.stars(count)

    override fun gates(count: Int) = "Gates $count/3"

    override fun ticketsOf(
        have: Int,
        max: Int,
    ) = "Tickets $have/$max"

    override fun floor(floor: Int) = "Floor $floor/100"

    override fun relics(count: Int) = "Relics $count"

    override fun keysOf(
        have: Int,
        max: Int,
    ) = "Keys $have/$max"

    override fun chargesOf(
        have: Int,
        max: Int,
    ) = "Entries $have/$max"

    override fun passes(count: Int) = "Cleared $count"

    override fun depth(depth: Int) = "Floor $depth"

    override fun landStep(
        step: Int,
        all: Int,
    ) = "Step $step/$all"

    override fun more(left: Int) = "Show more ($left)"

    override fun buy(tier: Int) = "Buy tier $tier"

    override fun craft(tier: Int) = "Craft tier $tier"

    override fun refineCount(count: Int) = if (count == 1) "1 stone" else "$count stones"

    override fun leftOver(percent: Int) = "Kept aside $percent%"

    override fun landTitle(name: String) = "Freer of $name"

    override fun roomTitle(floor: Int) = "Secret of floor $floor"

    override fun abyssTitle(depth: Int) = "Abyss floor $depth"
}

internal object JaQuestStrings : QuestStrings {
    override fun lowOdds(percent: Int) = "地域ボスの前。勝算が低いためまだ挑んでいません(推定勝率$percent%)"

    override fun bosses(count: Int) = "倒したボス ${count}体"

    override fun achievedCount(
        have: Int,
        all: Int,
    ) = "達成 $have/$all"

    override fun mapSpoken(
        difficulty: String,
        land: String,
        cleared: Int,
    ) = "六つの土地、$difficulty。現在は$land、地域ボスに勝った土地は${cleared}つ"

    override val collection = "図鑑"

    override fun generatedLand(number: String) = "新しい土地 $number"

    override fun collected(
        have: Int,
        all: Int,
    ) = "$have/${all}種"

    override fun tokens(count: Int) = "証 ${count}個"

    override val expedition = "遠征"
    override val adventure = "冒険"
    override val sections = "遠征と冒険"
    override val map = "六つの土地"
    override val difficulties = listOf("イージー", "ノーマル", "ハード", "ヘル")
    override val lands = listOf("森", "峡谷", "火山", "王都", "城塞", "夜の城")
    override val fronts = listOf("遠征路", "地域ボス", "夜の玉座", "星の塔", "迷宮", "ダンジョン", "深淵", "新しい土地")
    override val blockers =
        listOf(
            "戦えるキャラクターがいません。チームで出撃させるか、上限の回復を待ってください",
            "地域ボスの前ですが挑戦券がありません。星の光を集めるか週間上限のリセットで増えます",
            "地域ボスの前です。自動挑戦がオフなので手動で挑んでください",
            "地域ボスに敗れました。チームが強くなるとまた自動で挑みます",
            "地域ボスの前です。勝てる見込みが十分になると自動で挑みます",
            "このステージで敗れました。チームが強くなるとまた戦います",
            "夜の玉座が開きました。関門は自動で挑みます",
        )
    override val ticketSource = "挑戦券は星の光と週間上限のリセットで増えます"
    override val challenge = "地域ボスに手動で挑戦"
    override val challengeNow = "挑戦"
    override val autoBoss = "地域ボスに自動で挑戦"
    override val autoBossNote = "勝てる見込みが十分なときだけ挑戦券を使います"
    override val rematches = "ボス再戦"
    override val rematch = "もう一度戦う"
    override val noRematches = "倒したボスはまだいません"
    override val rematchNote = "勝つとそのボスの証を1つもらえます。負けても挑戦券は使います"
    override val lastFight = "直前の戦闘をもう一度見る"
    override val noFight = "まだ戦闘がありません"
    override val won = "勝利"
    override val lost = "敗北"
    override val tower = "星の塔"
    override val dungeons = "ダンジョン"
    override val labyrinth = "深淵の迷宮"
    override val throne = "夜の玉座"
    override val abyss = "深淵"
    override val newLands = "新しい土地"
    override val records = "実績と称号"
    override val achievements = "実績"
    override val titles = "集めた称号"
    override val noTitles = "まだありません"
    override val towerNote = "勝てる階まで1時間ごとに自動で登ります"
    override val locked = "未解放"

    override fun towerStrip(
        floor: Int,
        relic: Int?,
    ) = "現在${floor}階" + (relic?.let { "、次の遺物は${it}階" } ?: "")

    override val towerLocked = "最初の中ボスを越えると解放"
    override val dungeonNames = listOf("黄金ダンジョン", "鍛冶ダンジョン", "書庫ダンジョン")
    override val dungeonRewards = listOf("ゴールド", "強化石と装備", "スキル書")
    override val dungeonNote =
        "未勝利のダンジョンは自動で挑みます。あふれた鍵はお気に入り(未勝利なら勝ったダンジョン)に自動で使います"
    override val dungeonLocked = "最初の地域ボスに勝つと解放"
    override val favourite = "お気に入りのダンジョン"
    override val clearNow = "すぐ完了"
    override val cleared = "勝利済み"
    override val notCleared = "未勝利"
    override val labyrinthNote = "入場は週に1回分たまり、自動で入ります。分かれ道では最初の祝福を選びます"
    override val labyrinthLocked = "二番目の地域ボスに勝つと解放"
    override val blessings = "出現する祝福"
    override val blessingNames = listOf("武威", "活力", "慈悲", "守護", "猛毒", "復活", "延焼", "炸裂", "こだま")
    override val blessingEffects =
        listOf(
            "攻撃+15%",
            "体力+15%",
            "回復+25%",
            "開始時にシールド",
            "継続ダメージ+25%",
            "幻獣が一度起き上がる",
            "火傷が広がる",
            "割れたシールドでダメージ",
            "最初のスキルを2回",
        )
    override val throneNote = "3つの関門に自動で挑みます。3つ目に勝つと次の難易度が解放"
    override val throneLocked = "六つの土地の星をすべて集めると解放"
    override val abyssNote = "勝てる分だけ自動で下ります。5階ごとに装備"
    override val abyssLocked = "ヘルの夜の玉座に勝つと解放"
    override val landsNote = "1時間に1マスずつ自動で進みます"
    override val landsLocked = "イージーの夜の玉座に勝つと噂が流れます"
    override val rumors = "噂"
    override val legends = "伝説"
    override val achievementNames =
        listOf(
            "最初の中ボス",
            "最初の地域ボス",
            "イージー制覇",
            "ノーマル制覇",
            "ハード制覇",
            "ヘル制覇",
            "塔30階",
            "塔100階",
            "幻獣10",
            "幻獣40",
            "初捕獲",
            "魔物12種",
            "魔物48種",
            "大きな村",
            "初レジェンド",
            "迷宮10回",
            "深淵10階",
            "新しい土地",
            "熟練の隊長",
        )
    override val achievementGoals =
        listOf(
            "ステージ10突破",
            "ステージ20突破",
            "イージーの玉座",
            "ノーマルの玉座",
            "ハードの玉座",
            "ヘルの玉座",
            "星の塔30階",
            "星の塔100階",
            "幻獣10種",
            "幻獣40種",
            "魔物を1匹捕獲",
            "魔物12種",
            "魔物48種",
            "すべての施設が10段階",
            "レジェンド装備を持つ",
            "迷宮を10回突破",
            "深淵10階",
            "新しい土地を1つ解放",
            "1人の経験値10万",
        )
    override val achieved = "達成"
    override val notYet = "未達成"
    override val rename = "名前を変える"
    override val newName = "新しい名前"

    override fun nameCount(
        have: Int,
        limit: Int,
    ) = "$have/${limit}文字。超えた分は使われません"

    override val apply = "変更"
    override val again = "もう一度"
    override val irreversible = "元に戻せません。もう一度押すと実行"
    override val onceNote = "選んだ後に変えられるのは1回だけ"
    override val confirmChoice = "変えられるのは1回だけ。もう一度押すと決定"
    override val soldTitle = "売りました"
    override val buyBackNote = "同じ値段で買い戻せます"
    override val shop = "店と製作"
    override val shopNote = "店の品は3日ごとに入れ替わります"
    override val merchant = "旅の商人"
    override val noOffers = "残りの品はありません"
    override val tokenCraft = "証で作る"
    override val noTokens = "証はまだありません"
    override val boss = "ボス"
    override val part = "部位"
    override val quality = "等級"
    override val refine = "強化石の精製"
    override val refineNote = "鉱石から強化石を作ります"
    override val workTools = "仕事道具"
    override val workToolsNote = "道具は魔物の詳細画面で持たせます"
    override val job = "仕事"
    override val customSplit = "割合を自分で決める"
    override val splitNote = "割合の残りのゴールドはためます"
    override val autoPlacement = "魔物は自動で配置されます。任せたい魔物だけ固定"

    override fun stageOf(
        land: String,
        step: Int,
    ) = "$land ステージ$step"

    override fun stars(count: Int) = KoQuestStrings.stars(count)

    override fun gates(count: Int) = "関門 $count/3"

    override fun ticketsOf(
        have: Int,
        max: Int,
    ) = "挑戦券 $have/$max"

    override fun floor(floor: Int) = "$floor/100階"

    override fun relics(count: Int) = "遺物 ${count}個"

    override fun keysOf(
        have: Int,
        max: Int,
    ) = "鍵 $have/$max"

    override fun chargesOf(
        have: Int,
        max: Int,
    ) = "入場 $have/$max"

    override fun passes(count: Int) = "突破 ${count}回"

    override fun depth(depth: Int) = "${depth}階"

    override fun landStep(
        step: Int,
        all: Int,
    ) = "$step/${all}マス"

    override fun more(left: Int) = "もっと見る(${left}件)"

    override fun buy(tier: Int) = "${tier}段階を買う"

    override fun craft(tier: Int) = "${tier}段階を作る"

    override fun refineCount(count: Int) = "強化石 ${count}個"

    override fun leftOver(percent: Int) = "ためる割合 $percent%"

    override fun landTitle(name: String) = "${name}の解放者"

    override fun roomTitle(floor: Int) = "${floor}階の秘密"

    override fun abyssTitle(depth: Int) = "深淵${depth}階"
}
