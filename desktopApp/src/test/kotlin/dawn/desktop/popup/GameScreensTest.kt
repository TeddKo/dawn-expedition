package dawn.desktop.popup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dawn.core.game.GameCommand
import dawn.core.game.LockGear
import dawn.desktop.FakeSystemServices
import dawn.desktop.game.appState
import dawn.desktop.game.earlyGame
import dawn.desktop.game.lateGame
import dawn.desktop.text.KoStrings
import dawn.desktop.ui.NativeScene
import dawn.desktop.ui.NodeKind
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameScreensTest {
    private val played = mutableListOf<GameCommand>()
    private val challenged = mutableListOf<String?>()
    private val actions =
        UsageActions(
            {},
            {},
            {},
            { true },
            { UnlinkResult.Done },
            play = { played += it },
            challenge = { challenged += it },
        )

    private fun popup(state: dawn.desktop.AppState) =
        NativeScene { PopupContent(state, { 0 }, actions, FakeSystemServices(), PopupScreen.Usage) }

    private fun NativeScene.tabs() = all().singleOrNull { it.data.kind == NodeKind.Tabs }?.data

    private fun NativeScene.title() = all().first { it.data.kind == NodeKind.Screen }.data.label

    private fun NativeScene.tab(name: String) {
        val tabs = checkNotNull(tabs())
        act(tabs.label, "${tabs.options.indexOf(name)}")
    }

    @Test
    fun `원정대가 없으면 탐색 줄이 없고 있으면 사용량이 먼저다`() {
        popup(appState(null)).use { assertNull(it.tabs()) }
        popup(appState(earlyGame())).use {
            val tabs = checkNotNull(it.tabs())
            val game = KoStrings.game
            val quest = KoStrings.quest
            assertEquals(listOf(game.usage, quest.expedition, game.team, game.bag, game.village), tabs.options)
            assertEquals(0, tabs.selected)
        }
    }

    @Test
    fun `팀에서 캐릭터를 열고 돌아온다`() =
        popup(appState(earlyGame())).use {
            it.tab(KoStrings.game.team)
            assertEquals(KoStrings.game.team, it.title())
            it.act("새벽")
            assertEquals("새벽", it.title())
            assertNull(it.tabs(), "자세한 화면에는 탐색 줄 없음")
            it.act("새벽", "back")
            assertEquals(KoStrings.game.team, it.title())
        }

    @Test
    fun `가방의 장비를 열어 잠근다`() =
        popup(appState(earlyGame())).use {
            it.tab(KoStrings.game.bag)
            it.act(
                dawn.desktop.bag
                    .gearRows(earlyGame(), KoStrings)
                    .first()
                    .title,
            )
            it.act(KoStrings.game.lock)
            assertEquals(listOf<GameCommand>(LockGear(1, true)), played)
        }

    @Test
    fun `마을의 네 갈래를 오간다`() =
        popup(appState(lateGame())).use {
            it.tab(KoStrings.game.village)
            val rows = { kind: NodeKind -> it.all().count { node -> node.data.kind == kind } }
            assertEquals(8, rows(NodeKind.Menu))
            it.segment(1)
            assertEquals(24, rows(NodeKind.Choice))
            it.act(KoStrings.quest.more(16))
            assertEquals(40, rows(NodeKind.Choice))
            it.segment(2)
            assertEquals(8, rows(NodeKind.Note))
            it.segment(3)
            assertEquals(1, rows(NodeKind.Menu))
        }

    @Test
    fun `도감의 그림 칸을 눌러 자세한 화면을 열고 모르는 칸은 열리지 않는다`() =
        popup(appState(earlyGame())).use {
            it.tab(KoStrings.quest.expedition)
            it.segment(1)
            it.act(KoStrings.quest.collection)
            val drawn = { it.all().filter { node -> node.data.kind == NodeKind.Choice } }
            assertEquals(24, drawn().size, "보이는 만큼만 만듦")
            it.act(KoStrings.quest.more(4))
            val cells = drawn()
            assertEquals(40, cells.size)
            assertTrue(cells.all { node -> node.data.tone.startsWith("Cell") && node.data.text.isNotEmpty() })
            it.act("???")
            assertEquals(KoStrings.game.dex, it.title())
            val known = cells.single { node -> node.data.label != "???" }.data.label
            it.act(known)
            assertEquals(known, it.title())
            it.act(known, "back")
            it.act(KoStrings.game.dex, "back")
            assertEquals(KoStrings.quest.records, it.node(KoStrings.quest.records).data.label, "모험 갈래로 돌아옴")
        }

    @Test
    fun `캐릭터의 이름을 바꾼다`() =
        popup(appState(earlyGame())).use {
            it.tab(KoStrings.game.team)
            it.act("새벽")
            it.act(KoStrings.quest.rename)
            it.type("  노을  ")
            it.act(KoStrings.quest.apply)
            assertEquals(listOf<GameCommand>(dawn.core.game.RenameHero(dawn.core.usage.Tool.Claude, "노을")), played)
        }

    @Test
    fun `분해는 한 번 더 눌러야 하고 판 뒤에는 그 자리에서 되산다`() {
        var state by androidx.compose.runtime.mutableStateOf(appState(earlyGame()))
        NativeScene { PopupContent(state, { 0 }, actions, FakeSystemServices(), PopupScreen.Bag) }.use {
            val second =
                dawn.desktop.bag
                    .gearRows(earlyGame(), KoStrings)
                    .first { row -> row.id == 2 }
            it.act(second.title)
            it.act(KoStrings.game.melt)
            assertEquals(emptyList(), played)
            assertEquals(KoStrings.quest.again, it.node(KoStrings.game.melt).data.text)
            it.act(KoStrings.game.melt)
            assertEquals(listOf<GameCommand>(dawn.core.game.Melt(second.id)), played)

            val game = earlyGame()
            val sold = dawn.core.game.reduce(game.state, dawn.core.game.Sell(second.id), game.content)
            state = appState(game.copy(state = sold))
            it.redraw()
            assertEquals(KoStrings.quest.soldTitle, it.title())
        }
    }

    @Test
    fun `가방의 상점과 마을의 작업 도구, 배분 비율은 한 단계 안에 있다`() =
        popup(appState(lateGame())).use {
            val quest = KoStrings.quest
            it.tab(KoStrings.game.bag)
            it.act(quest.shop)
            assertEquals(quest.shop, it.title())
            it.act(quest.shop, "back")
            it.tab(KoStrings.game.village)
            it.act(quest.workTools)
            assertEquals(quest.workTools, it.title())
            it.act(quest.workTools, "back")
            it.segment(3)
            it.act(quest.customSplit)
            assertEquals(quest.customSplit, it.title())
        }

    @Test
    fun `원정에서 지도를 보고 직접 도전하고 자동 도전을 끈다`() {
        val game = lateGame()
        val boss = game.content.landBosses.first()
        val state = game.state.copy(stage = 460, tickets = 2, slain = setOf(boss), cleared = emptySet())
        val view = game.copy(state = state, lineup = listOf(dawn.desktop.game.CastMember("swordsman-f1")))
        popup(appState(view)).use {
            val quest = KoStrings.quest
            it.tab(quest.expedition)
            assertEquals(1, it.all().count { node -> node.data.kind == NodeKind.Map })
            it.act(quest.challenge)
            it.act(quest.autoBoss, "false")
            it.act(quest.rematches)
            val name =
                view.assets
                    .names("ko")
                    .bosses[view.content.midBosses.size]
                    .names
                    .first()
            it.act(name)
            assertEquals(listOf(null, boss), challenged)
            assertEquals(listOf<GameCommand>(dawn.core.game.SetAutoBoss(false)), played)
        }
    }

    @Test
    fun `모험의 모든 화면을 열고 돌아온다`() =
        popup(appState(lateGame())).use {
            val quest = KoStrings.quest
            it.tab(quest.expedition)
            it.segment(1)
            val titles =
                listOf(
                    quest.tower,
                    quest.dungeons,
                    quest.labyrinth,
                    quest.throne,
                    quest.abyss,
                    quest.newLands,
                    quest.records,
                )
            titles.forEach { title ->
                it.act(title)
                assertEquals(title, it.title())
                it.act(title, "back")
            }
        }
}
