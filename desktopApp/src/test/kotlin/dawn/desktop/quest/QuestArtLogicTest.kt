package dawn.desktop.quest

import androidx.compose.ui.unit.IntSize
import dawn.core.game.Dungeon
import dawn.core.usage.Tool
import dawn.desktop.bag.gearRows
import dawn.desktop.game.earlyGame
import dawn.desktop.game.emptyGame
import dawn.desktop.game.lateGame
import dawn.desktop.game.spritesOf
import dawn.desktop.statusbar.bannerOf
import dawn.desktop.statusbar.cachedBanners
import dawn.desktop.statusbar.iconOf
import dawn.desktop.text.Blocker
import dawn.desktop.text.Language
import dawn.desktop.text.stringsOf
import dawn.desktop.ui.ControlScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuestArtLogicTest {
    private val empty = emptyGame()
    private val late = lateGame()
    private val text = stringsOf(Language.Korean)

    private fun tower(floor: Int) = late.copy(state = late.state.copy(tower = floor))

    @Test
    fun `탑의 배너는 다음에 오를 구역의 배경과 그 구역의 수호자다`() {
        val art = pageBanner(QuestPage.Tower, tower(23))

        assertEquals(BannerArt("wide-tower-3", listOf("tower-30")), art)
    }

    @Test
    fun `탑의 층 줄은 지금 층 둘레와 다음 유물 층을 담는다`() {
        val strip = towerStrip(tower(22))

        assertEquals(listOf(20, 21, 22, 23, 24, 30), strip.floors)
        assertEquals(2, strip.current)
        assertEquals(listOf(true, true, true, false, false, false), strip.cleared)
        assertEquals(30, strip.nextRelic)
        assertEquals("tower-30", strip.icons.last()?.source)
        assertNull(strip.icons[1])
    }

    @Test
    fun `탑의 끝에서는 다음 유물 층이 없고 처음에는 지금 층이 없다`() {
        val top = towerStrip(tower(100))
        val start = towerStrip(tower(0))

        assertEquals((95..100).toList(), top.floors)
        assertNull(top.nextRelic)
        assertEquals(-1, start.current)
        assertEquals(10, start.nextRelic)
        assertTrue(10 in start.floors)
    }

    @Test
    fun `열리지 않은 곳의 배너와 줄 그림은 흐리다`() {
        listOf(QuestPage.Tower, QuestPage.Dungeons, QuestPage.Throne, QuestPage.Abyss, QuestPage.Lands).forEach {
            assertTrue(assertNotNull(pageBanner(it, empty)).dim, "$it")
            assertTrue(adventureIcon(it, empty).dim, "$it")
        }
        assertFalse(assertNotNull(pageBanner(QuestPage.Tower, late)).dim)
    }

    @Test
    fun `모두 쉬는 중이어도 열린 왕좌는 잠기지 않는다`() {
        val last = empty.content.economy.stages.perDifficulty
        val resting =
            empty.copy(
                state = empty.state.copy(stage = last, cleared = setOf(last), thrones = 0, gates = 0),
                lineup = emptyList(),
            )

        assertEquals(Blocker.NoFighters, blockerOf(resting))
        assertFalse(assertNotNull(pageBanner(QuestPage.Throne, resting)).dim)
    }

    @Test
    fun `던전의 배너는 좋아하는 던전을 따른다`() {
        val forge = late.copy(state = late.state.copy(favorite = Dungeon.Forge))

        assertEquals(BannerArt("wide-dungeon-forge", listOf("dungeon-forge")), pageBanner(QuestPage.Dungeons, forge))
    }

    @Test
    fun `기록의 배너에는 원정대장과 메인 환수가 선다`() {
        val sprites = spritesOf(late.state, late.assets).getValue(Tool.Claude)

        assertEquals(sprites.toList(), pageBanner(QuestPage.Records, late)?.guardians)
    }

    @Test
    fun `보스 다시 잡기의 줄마다 그 보스의 그림이 붙는다`() {
        val rows = rematchRows(late, text)

        assertEquals("mid-forest", rows.first().icon.source)
        assertEquals(rows.size, rows.map { it.icon.source }.distinct().size)
    }

    @Test
    fun `지도의 아직 닿지 않은 땅은 흐리다`() {
        val icons = mapIcons(empty)

        assertEquals(6, icons.size)
        assertEquals(listOf(false, true, true, true, true, true), icons.map { it.dim })
    }

    @Test
    fun `배너 설명은 곳과 수호자와 잠김을 읽어 준다`() {
        val art = assertNotNull(pageBanner(QuestPage.Tower, empty))

        val label = bannerLabel(empty, text.quest.tower, art, text)

        assertTrue(label.startsWith(text.quest.tower), label)
        assertTrue(label.endsWith(text.quest.locked), label)
        assertEquals(3, label.split(" · ").size, label)
    }

    /** 그림 기능은 Compose 장면이 한 번 열린 뒤에 쓸 수 있음. */
    @Test
    fun `모든 화면의 그림은 실제로 읽히고 배너는 몇 장만 남긴다`() {
        ControlScene(IntSize(1, 1)) {}.close()
        listOf(empty, earlyGame(), late).forEach { game ->
            QuestPage.entries.forEach { page ->
                pageBanner(page, game)?.let { assertEquals(164, bannerOf(it).width) }
                if (page.adventure) assertEquals(32, iconOf(adventureIcon(page, game)).width)
            }
            (mapIcons(game) + listOf(rematchIcon(game), fightIcon(game))).forEach { iconOf(it) }
            gearRows(game, text).forEach { iconOf(it.icon) }
        }
        iconOf(IconArt("item:shop"))
        assertTrue(cachedBanners <= 8)
    }
}
