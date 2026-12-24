package dawn.desktop.text

import dawn.core.game.AccessoryKind
import dawn.core.game.Consumable
import dawn.core.game.Facility
import dawn.core.game.Grade
import dawn.core.game.Material
import dawn.core.game.Modifier
import dawn.core.game.Refusal
import dawn.core.game.RuneKind
import dawn.core.game.Sink
import dawn.core.game.Slot
import dawn.core.game.SpendStyle
import java.util.Locale

/**
 * 게임 화면의 글. 직업, 환수, 보스 같은 콘텐츠의 이름은 [dawn.desktop.game.GameNames].
 *
 * 목록은 core의 enum 순서.
 */
interface GameStrings {
    val locale: Locale
    val usage: String
    val team: String
    val bag: String
    val village: String
    val dex: String
    val screens: String
    val fighting: String
    val resting: String
    val captain: String
    val look: String
    val gender: String
    val job: String
    val jobNote: String
    val path: String
    val trait: String
    val reroll: String
    val changeTrait: String
    val nature: String
    val mainPet: String
    val companions: String
    val autoCompanion: String
    val emptySlot: String
    val gear: String
    val noGear: String
    val enhance: String
    val runesTitle: String
    val noRunes: String
    val addRune: String
    val removeRune: String
    val combineRunes: String
    val skills: String
    val trainSkill: String
    val choose: String
    val emptyBag: String
    val equip: String
    val lock: String
    val unlock: String
    val locked: String
    val sell: String
    val melt: String
    val combine: String
    val reforgeButton: String
    val takeNew: String
    val keepOld: String
    val buyBack: String
    val summon: String
    val tidy: String
    val tidyHint: String
    val buy: String
    val craft: String
    val sellAll: String
    val materialsTitle: String
    val consumablesTitle: String
    val accessoriesTitle: String
    val skillBooks: String
    val noBeasts: String
    val noWorker: String
    val autoAssign: String
    val train: String
    val feed: String
    val release: String
    val releaseHint: String

    fun released(names: String): String

    val lockBeast: String
    val workingAt: String
    val upgrade: String
    val trainNow: String
    val split: String
    val reserve: String
    val noReserve: String
    val autoNote: String
    val invest: String
    val offer: String
    val unknown: String
    val skillsTitle: String
    val forms: String
    val refusals: List<String>
    val materials: List<String>
    val consumables: List<String>
    val grades: List<String>
    val slots: List<String>
    val facilities: List<String>
    val modifiers: List<String>
    val runes: List<String>
    val sinks: List<String>
    val styles: List<String>
    val accessoryKinds: List<String>
    val dexTabs: List<String>
    val villageTabs: List<String>
    val bagTabs: List<String>

    fun refusal(value: Refusal): String = refusals[value.ordinal]

    fun material(value: Material): String = materials[value.ordinal]

    fun consumable(value: Consumable): String = consumables[value.ordinal]

    fun grade(value: Grade): String = grades[value.ordinal]

    fun slot(value: Slot): String = slots[value.ordinal]

    fun facility(value: Facility): String = facilities[value.ordinal]

    fun modifier(value: Modifier): String = modifiers[value.ordinal]

    fun rune(value: RuneKind): String = runes[value.ordinal]

    fun sink(value: Sink): String = sinks[value.ordinal]

    fun style(value: SpendStyle): String = styles[value.ordinal]

    fun accessoryKind(value: AccessoryKind): String = accessoryKinds[value.ordinal]

    fun gold(amount: String): String

    fun stonesHeld(count: Int): String

    fun stones(count: Int): String

    fun books(count: Int): String

    fun shards(count: Int): String

    fun tickets(count: Int): String

    fun tokens(count: Int): String

    fun keys(count: Int): String

    fun level(level: Int): String

    fun stars(count: Int): String

    fun energy(percent: Int): String

    fun traitSlot(number: Int): String

    fun newNature(name: String): String

    fun keepNature(name: String): String

    fun companionSlot(number: Int): String

    fun enhanced(level: Int): String

    fun skillLevel(level: Int): String

    fun nextEgg(
        have: Long,
        need: Long,
    ): String

    fun equipOn(name: String): String

    fun wornBy(name: String): String

    fun enhanceOdds(percent: Int): String

    fun combineTitle(count: Int): String

    fun combineWith(names: String): String

    fun pickMore(count: Int): String

    val pickCombine: String

    val pickCombineNote: String

    fun reforge(option: String): String

    fun reforged(option: String): String

    fun owned(count: Int): String

    fun bagCount(count: Int): String

    fun tier(number: Int): String

    fun beastsLater(level: Int): String

    fun wage(amount: String): String

    fun facilityLevel(level: Int): String

    fun training(count: Int): String

    fun purse(amount: String): String

    fun reserveOf(amount: String): String

    fun projects(count: Int): String

    fun lighthouse(level: Int): String

    fun collected(
        found: Int,
        all: Int,
    ): String

    fun stage(number: Int): String

    fun percent(
        name: String,
        value: Int,
    ): String
}

internal object KoGameStrings : GameStrings {
    override val locale: Locale = Locale.KOREA
    override val usage = "사용량"
    override val team = "팀"
    override val bag = "가방"
    override val village = "마을"
    override val dex = "도감"
    override val screens = "화면"
    override val fighting = "출전 중"
    override val resting = "휴식 중"
    override val captain = "원정대장"
    override val look = "모습"
    override val gender = "성별"
    override val job = "직업"
    override val jobNote = "직업 변경은 하루 한 번"
    override val path = "전직"
    override val trait = "특성"
    override val reroll = "후보 다시 뽑기"
    override val changeTrait = "특성 바꾸기 (한 번)"
    override val nature = "성격"
    override val mainPet = "메인 환수 (고정)"
    override val companions = "동료"
    override val autoCompanion = "자동"
    override val emptySlot = "비워 두기"
    override val gear = "장비"
    override val noGear = "착용한 장비 없음"
    override val enhance = "강화"
    override val runesTitle = "룬"
    override val noRunes = "가진 룬 없음"
    override val addRune = "끼우기"
    override val removeRune = "빼기"
    override val combineRunes = "룬 합성"
    override val skills = "스킬"
    override val trainSkill = "수련"
    override val choose = "고르기"
    override val emptyBag = "가방이 비어 있음"
    override val equip = "착용"
    override val lock = "잠그기"
    override val unlock = "잠금 풀기"
    override val locked = "잠김"
    override val sell = "팔기"
    override val melt = "분해"
    override val combine = "합성"
    override val reforgeButton = "재련"
    override val takeNew = "새 옵션 받기"
    override val keepOld = "원래 옵션 유지"
    override val buyBack = "되사기"
    override val summon = "장비 소환"
    override val tidy = "알아서 정리"
    override val tidyHint =
        "좋은 장비를 끼고 남는 영웅 등급 이하는 팔거나 분해함. 분해는 되돌릴 수 없음. 한 시간마다 저절로도 하니 지킬 장비는 잠금"
    override val buy = "사기"
    override val craft = "만들기"
    override val sellAll = "모두 팔기"
    override val materialsTitle = "재료"
    override val consumablesTitle = "물약과 부적"
    override val accessoriesTitle = "동료 장신구"
    override val skillBooks = "스킬 책"
    override val noBeasts = "아직 잡은 마물 없음"
    override val noWorker = "일하는 마물 없음"
    override val autoAssign = "자동 배치"
    override val train = "훈련"
    override val feed = "먹이 주기"
    override val release = "다섯 마리 놓아주기"
    override val releaseHint = "같은 종 다섯이면 남긴 마물의 자질이 오름"

    override fun released(names: String) = "놓아줄 마물: $names"

    override val lockBeast = "잠그기"
    override val workingAt = "일"
    override val upgrade = "짓기"
    override val trainNow = "단련하기"
    override val split = "자동 배분"
    override val reserve = "남겨 둘 골드"
    override val noReserve = "없음"
    override val autoNote = "골드는 정한 비율로 한 시간마다 알아서 씀"
    override val invest = "사업에 투자"
    override val offer = "불빛 바치기"
    override val unknown = "아직 만나지 못함"
    override val skillsTitle = "기술"
    override val forms = "모습"
    override val refusals =
        listOf(
            "아직 시작 전",
            "대상이 없음",
            "아직 열리지 않음",
            "더 올릴 수 없음",
            "이미 했음",
            "착용 중",
            "가방이 가득 참",
            "골드 부족",
            "강화석 부족",
            "재료 부족",
            "별조각 부족",
            "도전권 부족",
            "증표 부족",
            "열쇠 부족",
            "입장 횟수 없음",
            "스킬 책 부족",
            "가진 것이 없음",
            "고른 수가 맞지 않음",
            "서로 맞지 않음",
            "지금은 할 수 없음",
            "잠겨 있음",
            "신화 장비는 팔거나 분해할 수 없음",
        )
    override val materials = listOf("광석", "약초", "물고기", "가죽")
    override val consumables =
        listOf("나무 부적", "은 부적", "금 부적", "체력 물약", "신성력 물약", "공격 물약", "방어 물약", "무력화 물약", "해독제", "저항 물약", "비약", "마물 먹이")
    override val grades = listOf("일반", "희귀", "영웅", "전설", "신화")
    override val slots = listOf("무기", "보조장비", "투구", "갑옷", "장갑", "신발", "목걸이", "반지")
    override val facilities = listOf("광산", "시장", "대장간", "약초원", "부두", "마물 우리", "여관", "서고")
    override val modifiers = listOf("공격", "체력", "회복량", "치명타", "화상 피해", "무력화", "보스 피해", "신성력 회복", "스킬 위력")
    override val runes = listOf("갈래 화살", "치유 보호막")
    override val sinks = listOf("팀 단련", "장비", "마을", "소모품")
    override val styles = listOf("균형", "전투 우선", "마을 우선")
    override val accessoryKinds = listOf("공격 장신구", "수호 장신구", "신성 장신구")
    override val dexTabs = listOf("환수", "마물", "보스", "영웅")
    override val villageTabs = listOf("일터", "마물", "시설", "골드")
    override val bagTabs = listOf("장비", "물품")

    override fun gold(amount: String) = "골드 $amount"

    override fun stonesHeld(count: Int) = "강화석 ${count}개"

    override fun stones(count: Int) = "강화석 $count"

    override fun books(count: Int) = "스킬 책 $count"

    override fun shards(count: Int) = "별조각 $count"

    override fun tickets(count: Int) = "도전권 $count"

    override fun tokens(count: Int) = "증표 $count"

    override fun keys(count: Int) = "열쇠 $count"

    override fun level(level: Int) = "Lv.$level"

    override fun stars(count: Int) = "자질 ★$count"

    override fun energy(percent: Int) = "기력 $percent%"

    override fun traitSlot(number: Int) = "특성 $number"

    override fun newNature(name: String) = "${name}${roParticle(name)} 바꾸기"

    override fun keepNature(name: String) = "$name 유지"

    override fun companionSlot(number: Int) = "동료 $number"

    override fun enhanced(level: Int) = "+$level"

    override fun skillLevel(level: Int) = "스킬 Lv.$level"

    override fun nextEgg(
        have: Long,
        need: Long,
    ) = "다음 알: 별빛 $have / $need"

    override fun equipOn(name: String) = "${name}에게 착용"

    override fun wornBy(name: String) = "$name 착용"

    override fun enhanceOdds(percent: Int) =
        "성공 확률 $percent%" + if (percent < 100) ". 실패하면 비용만 쓰고 단계는 그대로이며 다음 확률이 오름" else ""

    override fun combineTitle(count: Int) = "같은 등급 ${count}개 합성"

    override fun combineWith(names: String) = "합칠 장비: $names"

    override fun pickMore(count: Int) = "${count}개를 더 고르기"

    override val pickCombine = "합성 재료 고르기"

    override val pickCombineNote = "함께 합칠 장비를 직접 고름"

    override fun reforge(option: String) = "재련: $option"

    override fun reforged(option: String) = "새 옵션: $option"

    override fun owned(count: Int) = "${count}개"

    override fun bagCount(count: Int) = "남는 장비 ${count}개"

    override fun tier(number: Int) = "${number}단계 작업 도구"

    override fun beastsLater(level: Int) = "마물은 원정대 Lv.${level}부터"

    override fun wage(amount: String) = "시간당 골드 $amount"

    override fun facilityLevel(level: Int) = "${level}단계"

    override fun training(count: Int) = "단련 ${count}회"

    override fun purse(amount: String) = "모은 몫: 골드 $amount"

    override fun reserveOf(amount: String) = "골드 $amount"

    override fun projects(count: Int) = "마을 사업 ${count}개 완성"

    override fun lighthouse(level: Int) = "등대 $level"

    override fun collected(
        found: Int,
        all: Int,
    ) = "$found / $all"

    override fun stage(number: Int) = "스테이지 $number"

    override fun percent(
        name: String,
        value: Int,
    ) = "$name $value%"
}

internal object EnGameStrings : GameStrings {
    override val locale: Locale = Locale.US
    override val usage = "Usage"
    override val team = "Team"
    override val bag = "Bag"
    override val village = "Village"
    override val dex = "Dex"
    override val screens = "Screens"
    override val fighting = "Fighting"
    override val resting = "Resting"
    override val captain = "Captain"
    override val look = "Look"
    override val gender = "Gender"
    override val job = "Job"
    override val jobNote = "One job change a day"
    override val path = "Class"
    override val trait = "Trait"
    override val reroll = "Draw again"
    override val changeTrait = "Switch trait (once)"
    override val nature = "Nature"
    override val mainPet = "Main beast (fixed)"
    override val companions = "Companions"
    override val autoCompanion = "Automatic"
    override val emptySlot = "Keep empty"
    override val gear = "Gear"
    override val noGear = "No gear worn"
    override val enhance = "Enhance"
    override val runesTitle = "Runes"
    override val noRunes = "No runes yet"
    override val addRune = "Socket"
    override val removeRune = "Remove"
    override val combineRunes = "Combine runes"
    override val skills = "Skills"
    override val trainSkill = "Practice"
    override val choose = "Choose"
    override val emptyBag = "The bag is empty"
    override val equip = "Equip"
    override val lock = "Lock"
    override val unlock = "Unlock"
    override val locked = "Locked"
    override val sell = "Sell"
    override val melt = "Dismantle"
    override val combine = "Combine"
    override val reforgeButton = "Reforge"
    override val takeNew = "Take the new option"
    override val keepOld = "Keep the old option"
    override val buyBack = "Buy back"
    override val summon = "Summon gear"
    override val tidy = "Tidy up"
    override val tidyHint =
        "Wears the best gear and sells or dismantles spare Epic or lower. Dismantling cannot be undone. " +
            "Also runs every hour: lock what you keep"
    override val buy = "Buy"
    override val craft = "Craft"
    override val sellAll = "Sell all"
    override val materialsTitle = "Materials"
    override val consumablesTitle = "Potions and charms"
    override val accessoriesTitle = "Companion charms"
    override val skillBooks = "Skill books"
    override val noBeasts = "No monsters caught yet"
    override val noWorker = "No worker"
    override val autoAssign = "Automatic"
    override val train = "Train"
    override val feed = "Feed"
    override val release = "Release five"
    override val releaseHint = "Five of a kind raise the quality of the one you keep"

    override fun released(names: String) = "Releases $names"

    override val lockBeast = "Lock"
    override val workingAt = "Job"
    override val upgrade = "Build"
    override val trainNow = "Train the team"
    override val split = "Automatic spending"
    override val reserve = "Gold to keep"
    override val noReserve = "None"
    override val autoNote = "Gold is spent by these shares on its own, every hour"
    override val invest = "Fund the project"
    override val offer = "Offer light"
    override val unknown = "Not met yet"
    override val skillsTitle = "Skills"
    override val forms = "Forms"
    override val refusals =
        listOf(
            "Not started yet",
            "Nothing there",
            "Not open yet",
            "Already at the top",
            "Already done",
            "Being worn",
            "Bag is full",
            "Not enough gold",
            "Not enough stones",
            "Not enough materials",
            "Not enough shards",
            "Not enough tickets",
            "Not enough boss tokens",
            "No keys",
            "No entries left",
            "Not enough skill books",
            "None in stock",
            "Wrong number picked",
            "They do not match",
            "Not possible now",
            "Locked",
            "Mythic gear cannot be sold or dismantled",
        )
    override val materials = listOf("Ore", "Herb", "Fish", "Leather")
    override val consumables =
        listOf(
            "Wood charm",
            "Silver charm",
            "Gold charm",
            "Health potion",
            "Mana potion",
            "Attack potion",
            "Defense potion",
            "Stagger potion",
            "Antidote",
            "Resist potion",
            "Elixir",
            "Monster feed",
        )
    override val grades = listOf("Common", "Rare", "Epic", "Legendary", "Mythic")
    override val slots = listOf("Weapon", "Offhand", "Helm", "Armor", "Gloves", "Boots", "Necklace", "Ring")
    override val facilities = listOf("Mine", "Market", "Forge", "Herb garden", "Dock", "Monster pen", "Inn", "Library")
    override val modifiers =
        listOf(
            "Attack",
            "Health",
            "Healing",
            "Critical",
            "Burn damage",
            "Stagger",
            "Boss damage",
            "Mana regen",
            "Skill power",
        )
    override val runes = listOf("Split arrow", "Healing shield")
    override val sinks = listOf("Training", "Gear", "Village", "Supplies")
    override val styles = listOf("Balanced", "Battle", "Village")
    override val accessoryKinds = listOf("Attack charm", "Guard charm", "Mana charm")
    override val dexTabs = listOf("Beasts", "Monsters", "Bosses", "Heroes")
    override val villageTabs = listOf("Jobs", "Monsters", "Build", "Gold")
    override val bagTabs = listOf("Gear", "Items")

    override fun gold(amount: String) = "$amount gold"

    override fun stonesHeld(count: Int) = "Stones $count"

    override fun stones(count: Int) = if (count == 1) "1 stone" else "$count stones"

    override fun books(count: Int) = "Skill books $count"

    override fun shards(count: Int) = "Star shards $count"

    override fun tickets(count: Int) = "Tickets $count"

    override fun tokens(count: Int) = "Boss tokens $count"

    override fun keys(count: Int) = "Keys $count"

    override fun level(level: Int) = "Lv.$level"

    override fun stars(count: Int) = "★$count"

    override fun energy(percent: Int) = "Energy $percent%"

    override fun traitSlot(number: Int) = "Trait $number"

    override fun newNature(name: String) = "Take $name"

    override fun keepNature(name: String) = "Keep $name"

    override fun companionSlot(number: Int) = "Companion $number"

    override fun enhanced(level: Int) = "+$level"

    override fun skillLevel(level: Int) = "Skill Lv.$level"

    override fun nextEgg(
        have: Long,
        need: Long,
    ) = "Next egg: starlight $have / $need"

    override fun equipOn(name: String) = "Equip on $name"

    override fun wornBy(name: String) = "Worn by $name"

    override fun enhanceOdds(percent: Int) =
        "$percent% to succeed" +
            if (percent < 100) ". A failure spends the cost, keeps the level and raises the next odds" else ""

    override fun combineTitle(count: Int) = "Combine $count of this grade"

    override fun combineWith(names: String) = "Uses $names"

    override fun pickMore(count: Int) = "Pick $count more"

    override val pickCombine = "Choose what to combine"

    override val pickCombineNote = "Pick the other pieces yourself"

    override fun reforge(option: String) = "Reforge: $option"

    override fun reforged(option: String) = "New option: $option"

    override fun owned(count: Int) = "x$count"

    override fun bagCount(count: Int) = "Spare gear $count"

    override fun tier(number: Int) = "Tier $number work tool"

    override fun beastsLater(level: Int) = "Monsters join from party Lv.$level"

    override fun wage(amount: String) = "$amount gold an hour"

    override fun facilityLevel(level: Int) = "Level $level"

    override fun training(count: Int) = if (count == 1) "Trained 1 time" else "Trained $count times"

    override fun purse(amount: String) = "Saved: $amount gold"

    override fun reserveOf(amount: String) = "$amount gold"

    override fun projects(count: Int) = "Village projects done: $count"

    override fun lighthouse(level: Int) = "Lighthouse $level"

    override fun collected(
        found: Int,
        all: Int,
    ) = "$found of $all"

    override fun stage(number: Int) = "Stage $number"

    override fun percent(
        name: String,
        value: Int,
    ) = "$name $value%"
}

internal object JaGameStrings : GameStrings {
    override val locale: Locale = Locale.JAPAN
    override val usage = "使用量"
    override val team = "チーム"
    override val bag = "かばん"
    override val village = "村"
    override val dex = "図鑑"
    override val screens = "画面"
    override val fighting = "出撃中"
    override val resting = "休憩中"
    override val captain = "遠征隊長"
    override val look = "見た目"
    override val gender = "性別"
    override val job = "職業"
    override val jobNote = "職業の変更は1日1回"
    override val path = "上級職"
    override val trait = "特性"
    override val reroll = "候補を引き直す"
    override val changeTrait = "特性を変える(1回)"
    override val nature = "性格"
    override val mainPet = "メイン幻獣(固定)"
    override val companions = "仲間"
    override val autoCompanion = "自動"
    override val emptySlot = "空けておく"
    override val gear = "装備"
    override val noGear = "装備していません"
    override val enhance = "強化"
    override val runesTitle = "ルーン"
    override val noRunes = "ルーンはまだありません"
    override val addRune = "はめる"
    override val removeRune = "外す"
    override val combineRunes = "ルーン合成"
    override val skills = "スキル"
    override val trainSkill = "修練"
    override val choose = "選ぶ"
    override val emptyBag = "かばんは空です"
    override val equip = "装備"
    override val lock = "ロック"
    override val unlock = "ロック解除"
    override val locked = "ロック中"
    override val sell = "売る"
    override val melt = "分解"
    override val combine = "合成"
    override val reforgeButton = "鍛え直す"
    override val takeNew = "新しい効果にする"
    override val keepOld = "元の効果のまま"
    override val buyBack = "買い戻す"
    override val summon = "装備を召喚"
    override val tidy = "おまかせ整理"
    override val tidyHint = "良い装備を身につけ、余ったエピック以下は売るか分解します。分解は元に戻せません。1時間ごとに自動でも行うので、残したい装備はロック"
    override val buy = "買う"
    override val craft = "作る"
    override val sellAll = "すべて売る"
    override val materialsTitle = "素材"
    override val consumablesTitle = "薬と護符"
    override val accessoriesTitle = "仲間の装身具"
    override val skillBooks = "スキル書"
    override val noBeasts = "捕まえた魔物はまだいません"
    override val noWorker = "働く魔物なし"
    override val autoAssign = "自動で配置"
    override val train = "訓練"
    override val feed = "えさをやる"
    override val release = "5匹を放す"
    override val releaseHint = "同じ種を5匹で、残す魔物の素質が上がります"

    override fun released(names: String) = "放す魔物: $names"

    override val lockBeast = "ロック"
    override val workingAt = "仕事"
    override val upgrade = "建てる"
    override val trainNow = "鍛錬する"
    override val split = "自動の使い分け"
    override val reserve = "残しておくゴールド"
    override val noReserve = "なし"
    override val autoNote = "ゴールドはこの割合で1時間ごとに自動で使います"
    override val invest = "事業に出資"
    override val offer = "灯りを捧げる"
    override val unknown = "まだ出会っていません"
    override val skillsTitle = "技"
    override val forms = "姿"
    override val refusals =
        listOf(
            "まだ始まっていません",
            "対象がありません",
            "まだ解放されていません",
            "これ以上は上げられません",
            "すでに済みです",
            "装備中です",
            "かばんがいっぱいです",
            "ゴールドが足りません",
            "強化石が足りません",
            "素材が足りません",
            "星のかけらが足りません",
            "挑戦券が足りません",
            "証が足りません",
            "鍵がありません",
            "入場回数がありません",
            "スキル書が足りません",
            "持っていません",
            "数が合いません",
            "種類がそろっていません",
            "今はできません",
            "ロック中です",
            "神話の装備は売却も分解もできません",
        )
    override val materials = listOf("鉱石", "薬草", "魚", "革")
    override val consumables =
        listOf("木の護符", "銀の護符", "金の護符", "体力の薬", "神聖力の薬", "攻撃の薬", "防御の薬", "崩しの薬", "解毒薬", "耐性の薬", "秘薬", "魔物のえさ")
    override val grades = listOf("ノーマル", "レア", "エピック", "レジェンド", "神話")
    override val slots = listOf("武器", "補助装備", "兜", "鎧", "手袋", "靴", "首飾り", "指輪")
    override val facilities = listOf("鉱山", "市場", "鍛冶場", "薬草園", "桟橋", "魔物小屋", "宿屋", "書庫")
    override val modifiers = listOf("攻撃", "体力", "回復量", "会心", "火傷ダメージ", "崩し値", "ボスダメージ", "神聖力回復", "スキル威力")
    override val runes = listOf("分かれ矢", "癒やしの盾")
    override val sinks = listOf("チーム鍛錬", "装備", "村", "消耗品")
    override val styles = listOf("バランス", "戦い優先", "村優先")
    override val accessoryKinds = listOf("攻撃の装身具", "守りの装身具", "神聖の装身具")
    override val dexTabs = listOf("幻獣", "魔物", "ボス", "英雄")
    override val villageTabs = listOf("仕事場", "魔物", "施設", "金")
    override val bagTabs = listOf("装備", "持ち物")

    override fun gold(amount: String) = "${amount}ゴールド"

    override fun stonesHeld(count: Int) = "強化石 ${count}個"

    override fun stones(count: Int) = "強化石 $count"

    override fun books(count: Int) = "スキル書 $count"

    override fun shards(count: Int) = "星のかけら $count"

    override fun tickets(count: Int) = "挑戦券 $count"

    override fun tokens(count: Int) = "証 $count"

    override fun keys(count: Int) = "鍵 $count"

    override fun level(level: Int) = "Lv.$level"

    override fun stars(count: Int) = "素質★$count"

    override fun energy(percent: Int) = "気力 $percent%"

    override fun traitSlot(number: Int) = "特性 $number"

    override fun newNature(name: String) = "${name}に変える"

    override fun keepNature(name: String) = "${name}のまま"

    override fun companionSlot(number: Int) = "仲間 $number"

    override fun enhanced(level: Int) = "+$level"

    override fun skillLevel(level: Int) = "スキル Lv.$level"

    override fun nextEgg(
        have: Long,
        need: Long,
    ) = "次の卵: 星の光 $have / $need"

    override fun equipOn(name: String) = "${name}に装備"

    override fun wornBy(name: String) = "${name}が装備中"

    override fun enhanceOdds(percent: Int) =
        "成功率$percent%" + if (percent < 100) "。失敗すると費用だけ使い、段階はそのままで次の成功率が上がります" else ""

    override fun combineTitle(count: Int) = "同じ等級を${count}個合成"

    override fun combineWith(names: String) = "合成する装備: $names"

    override fun pickMore(count: Int) = "あと${count}個選ぶ"

    override val pickCombine = "合成の素材を選ぶ"

    override val pickCombineNote = "一緒に合成する装備を自分で選びます"

    override fun reforge(option: String) = "鍛え直し: $option"

    override fun reforged(option: String) = "新しい効果: $option"

    override fun owned(count: Int) = "${count}個"

    override fun bagCount(count: Int) = "余りの装備 ${count}個"

    override fun tier(number: Int) = "${number}段階の仕事道具"

    override fun beastsLater(level: Int) = "魔物は遠征隊Lv.${level}から"

    override fun wage(amount: String) = "1時間に${amount}ゴールド"

    override fun facilityLevel(level: Int) = "${level}段階"

    override fun training(count: Int) = "鍛錬 ${count}回"

    override fun purse(amount: String) = "ためた分: ${amount}ゴールド"

    override fun reserveOf(amount: String) = "${amount}ゴールド"

    override fun projects(count: Int) = "村の事業 ${count}件完成"

    override fun lighthouse(level: Int) = "灯台 $level"

    override fun collected(
        found: Int,
        all: Int,
    ) = "$found / $all"

    override fun stage(number: Int) = "ステージ $number"

    override fun percent(
        name: String,
        value: Int,
    ) = "$name $value%"
}

/** 받침이 없거나 ㄹ 받침이면 "로", 그 밖의 받침은 "으로". */
private fun roParticle(word: String): String {
    val jong = word.lastOrNull()?.takeIf { it in '가'..'힣' }?.let { (it - '가') % 28 } ?: 0
    return if (jong == 0 || jong == 8) "로" else "으로"
}
