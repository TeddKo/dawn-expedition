package dawn.desktop.game

import dawn.core.game.AssignJob
import dawn.core.game.Beast
import dawn.core.game.BuyTraining
import dawn.core.game.ChooseNature
import dawn.core.game.Combine
import dawn.core.game.Enhance
import dawn.core.game.Equip
import dawn.core.game.Facility
import dawn.core.game.Gear
import dawn.core.game.Grade
import dawn.core.game.LockGear
import dawn.core.game.Melt
import dawn.core.game.PathChoice
import dawn.core.game.Price
import dawn.core.game.Refusal
import dawn.core.game.Release
import dawn.core.game.Sell
import dawn.core.game.Slot
import dawn.core.game.UpgradeFacility
import dawn.core.game.beastRef
import dawn.core.usage.Tool
import dawn.desktop.bag.gearActions
import dawn.desktop.bag.gearRows
import dawn.desktop.dex.DexKind
import dawn.desktop.dex.dexCells
import dawn.desktop.team.chosenPath
import dawn.desktop.team.companionPicks
import dawn.desktop.team.jobPick
import dawn.desktop.team.memberRows
import dawn.desktop.team.natureActions
import dawn.desktop.team.pathActions
import dawn.desktop.text.EnStrings
import dawn.desktop.text.JaStrings
import dawn.desktop.text.KoGameStrings
import dawn.desktop.text.KoStrings
import dawn.desktop.text.Language
import dawn.desktop.village.beastActions
import dawn.desktop.village.facilityActions
import dawn.desktop.village.jobPicks
import dawn.desktop.village.trainingAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ViewLogicTest {
    @Test
    fun `규칙이 거절하는 것은 메뉴에 두지 않는다`() {
        val base = emptyGame()
        val species =
            base.content.beasts
                .first()
                .key
        val beasts = (1..2).associateWith { Beast(it, species, 1) }
        val (tool, hero) =
            base.state.heroes.entries
                .single()
                .toPair()
        val today = (base.state.collectedAt + base.zoneOffset).floorDiv(24 * 60 * 60_000L)
        val state =
            base.state.copy(
                beasts = beasts,
                companions = listOf(beastRef(1), null),
                pinnedSlots = setOf(0),
                heroes = mapOf(tool to hero.copy(jobChangedDay = today)),
            )
        val game = GameView(state, viewAssets)

        val assigned = jobPicks(game, KoStrings).first().commands.filterIsInstance<AssignJob>()
        assertEquals(emptyList<Int>(), assigned.map { it.id }.filter { it == 1 })
        val job = jobPick(game, tool, KoStrings)
        assertEquals(1, job.options.size)
        assertEquals(0, job.selected)
    }

    @Test
    fun `강화에는 성공 확률을 적고 실패할 수 있으면 실패의 결과를 적는다`() {
        val base = emptyGame()
        val (tool, hero) =
            base.state.heroes.entries
                .single()
                .toPair()

        fun detail(level: Int): String {
            val state =
                base.state.copy(
                    stage = 200,
                    gold = 1e15,
                    stones = 1_000,
                    bag = mapOf(1 to Gear(1, Slot.Ring, Grade.Common, 0, 10.0)),
                    heroes =
                        mapOf(
                            tool to hero.copy(gear = mapOf(Slot.Ring to 1), enhance = mapOf(Slot.Ring to level)),
                        ),
                )
            return gearActions(GameView(state, viewAssets), 1, KoStrings, VIEW_NOW)
                .single { it.command is Enhance }
                .detail
        }

        assertTrue("100%" in detail(0), detail(0))
        assertFalse("실패" in detail(0), detail(0))
        val risky = (0..20).map(::detail).first { "100%" !in it }
        assertTrue("실패" in risky && "%" in risky, risky)
    }

    @Test
    fun `드는 골드는 올리고 가진 골드는 버려 보인다`() {
        fun price(gold: Double) = priceText(Price(gold = gold), KoStrings.game)

        assertEquals(KoStrings.game.gold("1,000"), price(999.2))
        assertEquals(KoStrings.game.gold("1.3만"), price(12_340.0))
        assertEquals("999", amountText(999.9, KoStrings.game.locale))
        assertEquals("1.2만", amountText(12_340.0, KoStrings.game.locale))
    }

    @Test
    fun `전직은 갈래마다 효과를 적고 고른 갈래의 효과도 남긴다`() {
        val base = emptyGame()
        val (tool, hero) =
            base.state.heroes.entries
                .single()
                .toPair()
        val heroes = mapOf(tool to hero.copy(paths = mapOf(hero.job to PathChoice(VIEW_NOW))))
        val open = GameView(base.state.copy(heroes = heroes), viewAssets)

        val offers = pathActions(open, tool, KoStrings)

        assertTrue("보호막" in offers.first().detail, offers.first().detail)
        val picked = mapOf(tool to hero.copy(paths = mapOf(hero.job to PathChoice(VIEW_NOW, chosen = 0))))
        val chosen = chosenPath(GameView(base.state.copy(heroes = picked), viewAssets), tool, KoStrings)
        assertTrue("성기사" in chosen.orEmpty() && "보호막" in chosen.orEmpty(), chosen)
    }

    @Test
    fun `합성은 가장 낮은 것부터 넣어 셋을 모두 보여주고 분해는 잃는 장비를 적는다`() {
        val base = emptyGame()
        val values = listOf(50.0, 90.0, 20.0, 10.0, 60.0)
        val bag =
            values.withIndex().associate { (index, value) ->
                index + 1 to Gear(index + 1, Slot.Ring, Grade.Common, 0, value)
            }
        val game = GameView(base.state.copy(bag = bag), viewAssets)

        val actions = gearActions(game, 1, KoStrings, VIEW_NOW)

        val combine = actions.single { it.command is Combine }
        assertEquals(listOf(1, 4, 3), (combine.command as Combine).ids)
        listOf("#1", "#4", "#3").forEach { assertTrue(it in combine.detail, combine.detail) }
        val melt = actions.single { it.command is Melt }
        assertTrue("#1" in melt.detail, melt.detail)
    }

    @Test
    fun `놓아주기는 규칙이 고른 다섯의 이름을 보여주고 누를 수 있다`() {
        val base = emptyGame()
        val species =
            base.content.beasts
                .first()
                .key
        val beasts = (1..6).associateWith { Beast(it, species, 1) }
        val game = GameView(base.state.copy(beasts = beasts), viewAssets)

        val release = beastActions(game, 1, KoStrings).single { it.command is Release }

        assertEquals(true, release.enabled, release.detail)
        (2..6).forEach { assertTrue("#$it" in release.detail, release.detail) }
    }

    @Test
    fun `성격 이름의 받침에 맞춰 조사를 붙인다`() {
        assertEquals("강건으로 바꾸기", KoGameStrings.newNature("강건"))
        assertEquals("예리로 바꾸기", KoGameStrings.newNature("예리"))
    }

    @Test
    fun `거절 까닭마다 세 언어의 짧은 글이 있다`() =
        listOf(KoStrings, EnStrings, JaStrings).forEach { text ->
            val said = Refusal.entries.map { text.game.refusal(it) }
            assertEquals(Refusal.entries.size, said.filter { it.isNotBlank() }.distinct().size, "$said")
        }

    @Test
    fun `원정대 줄은 직업과 레벨과 싸우는지를 보인다`() {
        val row = memberRows(appState(earlyGame()), earlyGame(), VIEW_NOW).single()
        assertEquals(Tool.Claude, row.tool)
        assertEquals("새벽", row.title)
        assertTrue("검사" in row.caption && "Lv." in row.caption, row.caption)
        assertTrue(row.picture.startsWith("swordsman-f"), row.picture)
    }

    @Test
    fun `단련의 가격과 막힌 까닭은 quoteOf에서 온다`() {
        val rich = trainingAction(earlyGame(), KoStrings)
        assertTrue(rich.enabled)
        assertEquals(BuyTraining, rich.command)
        val poor = earlyGame().let { it.copy(state = it.state.copy(gold = 0.0)) }
        val action = trainingAction(poor, KoStrings)
        assertFalse(action.enabled)
        assertTrue(KoStrings.game.refusal(Refusal.Gold) in action.detail, action.detail)
    }

    @Test
    fun `착용한 장비는 끼고 있는 캐릭터에게 다시 권하지 않고 팔 수 없다`() {
        val actions = gearActions(earlyGame(), 1, KoStrings, VIEW_NOW)
        assertTrue(actions.none { it.command == Equip(Tool.Claude, 1) }, "$actions")
        assertTrue(actions.none { it.command == Sell(1) }, "못 하는 일은 단추를 두지 않음: $actions")
        assertTrue(actions.any { it.command == LockGear(1, true) })
        assertTrue(actions.none { it.command == LockGear(1, false) })
    }

    @Test
    fun `착용하지 않은 장비는 착용과 팔기를 권한다`() {
        val actions = gearActions(earlyGame(), 2, KoStrings, VIEW_NOW)
        assertTrue(actions.single { it.command == Equip(Tool.Claude, 2) }.enabled)
        assertTrue(actions.single { it.command == Sell(2) }.enabled)
        assertEquals(5, gearRows(earlyGame(), KoStrings).size)
        assertEquals(1, gearRows(earlyGame(), KoStrings).first().id, "착용한 것이 먼저")
    }

    @Test
    fun `시설은 비용이나 까닭을 보인다`() {
        val actions = facilityActions(earlyGame(), KoStrings)
        assertEquals(Facility.entries.map(::UpgradeFacility), actions.map { it.command })
        assertTrue(actions.all { it.detail.isNotBlank() })
    }

    @Test
    fun `성격 제안이 있을 때만 두 선택을 보인다`() {
        assertEquals(emptyList(), natureActions(earlyGame(), Tool.Claude, KoStrings))
        val offered = lateGame()
        val species =
            offered.state.heroes
                .getValue(Tool.Claude)
                .mainPet
        assertEquals(
            listOf(ChooseNature(species, false), ChooseNature(species, true)),
            natureActions(offered, Tool.Claude, KoStrings).map { it.command },
        )
    }

    @Test
    fun `동료 후보에는 메인 환수가 없고 일 후보는 자동이 먼저다`() {
        val game = lateGame()
        val mains =
            game.state.heroes.values
                .map { it.mainPet }
        val picks = companionPicks(game, KoStrings)
        assertEquals(2, picks.size)
        val names = viewAssets.names("ko").species
        mains.forEach { assertTrue(names.getValue(it).name !in picks[0].options) }
        val jobs = jobPicks(game, KoStrings)
        assertEquals(8, jobs.size)
        assertEquals(KoStrings.auto, jobs.first().options.first())
        assertTrue(
            jobs
                .first()
                .commands
                .filterNotNull()
                .all { it is AssignJob },
        )
    }

    @Test
    fun `도감은 모르는 것의 이름을 가리고 아는 수를 센다`() {
        val early = dexCells(earlyGame(), DexKind.Pets, KoStrings)
        assertEquals(40, early.size)
        assertEquals(1, early.count { it.known })
        assertTrue(early.filterNot { it.known }.all { it.name == "???" })
        assertEquals(48, dexCells(earlyGame(), DexKind.Beasts, KoStrings).size)
        assertEquals(0, dexCells(earlyGame(), DexKind.Bosses, KoStrings).count { it.known })
        val late = dexCells(lateGame(), DexKind.Bosses, KoStrings)
        assertTrue(late.all { it.known }, "${late.filterNot { it.known }}")
        assertEquals(36, dexCells(earlyGame(), DexKind.Heroes, KoStrings).size)
    }

    @Test
    fun `세 언어의 도감 이름이 있다`() {
        val game = lateGame()
        listOf(Language.English to EnStrings, Language.Japanese to JaStrings).forEach { (_, text) ->
            DexKind.entries.forEach { kind ->
                val cells = dexCells(game, kind, text).filter { it.known }
                assertTrue(cells.isNotEmpty() && cells.all { it.name.isNotBlank() }, "$kind")
                assertTrue(cells.none { cell -> cell.name.any { it in '가'..'힣' } }, "$kind ${cells.map { it.name }}")
            }
        }
    }
}
