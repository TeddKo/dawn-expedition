package dawn.desktop.quest

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import dawn.core.usage.Tool
import dawn.desktop.FakeSystemServices
import dawn.desktop.game.CastMember
import dawn.desktop.game.VIEW_NOW
import dawn.desktop.game.appState
import dawn.desktop.game.lateGame
import dawn.desktop.popup.PopupContent
import dawn.desktop.popup.PopupScreen
import dawn.desktop.text.KoStrings
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.NativeScene
import dawn.desktop.ui.NodeKind
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class QuestArtScreenTest {
    private val game =
        lateGame().let {
            it.copy(state = it.state.copy(tickets = 2), lineup = listOf(CastMember("archer-f1", Tool.Claude)))
        }
    private val quest = KoStrings.quest
    private val actions = UsageActions({}, {}, {}, { true }, { UnlinkResult.Done })

    private fun windows(block: ControlScene.() -> Unit) =
        ControlScene(IntSize(360, 900)) {
            AppTheme(dark = false) {
                PopupContent(appState(game), { VIEW_NOW }, actions, FakeSystemServices(), PopupScreen.Usage)
            }
        }.use(block)

    private fun names(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .map { it.text } +
            node.children.flatMap(::names)

    private fun ControlScene.tabTo(name: String) {
        repeat(40) {
            press(Key.Tab)
            val focused = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }
            if (focused != null && name in names(focused)) return
        }
        error("Tab으로 닿지 않음: $name")
    }

    @Test
    fun `Windows에서 키보드만으로 모험의 모든 화면을 열고 돌아온다`() =
        windows {
            choose(quest.expedition)
            click(quest.adventure)
            adventureRows(game, KoStrings).filter { it.page != QuestPage.Dex }.forEach { row ->
                tabTo(row.title)
                press(Key.Enter)
                val art = assertNotNull(pageBanner(row.page, game))
                assertNotNull(find(bannerLabel(game, row.title, art, KoStrings)), "${row.page} 배너 설명")
                tabTo(KoStrings.back)
                press(Key.Enter)
                assertNotNull(find(row.title), "${row.page} 돌아옴")
            }
        }

    @Test
    fun `Windows에서 키보드로 보스 다시 잡기의 줄에 닿는다`() =
        windows {
            choose(quest.expedition)
            tabTo(quest.rematches)
            press(Key.Enter)
            val first = rematchRows(game, KoStrings).first()
            tabTo("${first.name}, ${quest.rematch}")
        }

    @Test
    fun `macOS 화면에도 배너와 줄 그림을 보낸다`() =
        NativeScene { PopupContent(appState(game), { VIEW_NOW }, actions, FakeSystemServices(), PopupScreen.Usage) }
            .use { scene ->
                val tabs = scene.all().single { it.data.kind == NodeKind.Tabs }.data
                scene.act(tabs.label, "${tabs.options.indexOf(quest.expedition)}")
                val map = scene.all().single { it.data.kind == NodeKind.Map }.data
                assertEquals(6, map.pictures.count { it.isNotEmpty() })
                assertEquals(1, scene.all().count { it.data.kind == NodeKind.Banner })
                scene.segment(1)
                val rows = scene.all().filter { it.data.kind == NodeKind.NavRow }
                assertTrue(rows.isNotEmpty() && rows.all { it.data.pictures.size == 1 })
                scene.act(quest.tower)
                val banner = scene.all().single { it.data.kind == NodeKind.Banner }.data
                assertTrue(banner.label.startsWith(quest.tower), banner.label)
                assertEquals(1, banner.pictures.size)
            }
}
