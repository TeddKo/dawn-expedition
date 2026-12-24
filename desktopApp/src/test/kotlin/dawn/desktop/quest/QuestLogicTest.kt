package dawn.desktop.quest

import dawn.core.game.Front
import dawn.core.world.WorldProgress
import dawn.core.world.advanceWorld
import dawn.core.world.startWorld
import dawn.desktop.game.GameView
import dawn.desktop.game.earlyGame
import dawn.desktop.game.emptyGame
import dawn.desktop.game.lateGame
import dawn.desktop.text.Blocker
import dawn.desktop.text.EnStrings
import dawn.desktop.text.JaStrings
import dawn.desktop.text.KoStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuestLogicTest {
    private fun atBoss(
        tickets: Int,
        auto: Boolean = true,
        lost: Boolean = false,
    ): GameView {
        val game = emptyGame()
        val state = game.state
        val march = if (lost) state.march.copy(lost = mapOf(Front.Boss to 1L)) else state.march
        val next = state.copy(stage = 20, tickets = tickets, autoBoss = auto, march = march)
        return game.copy(state = next, lineup = listOf(dawn.desktop.game.CastMember("x")))
    }

    @Test
    fun `스테이지로 난이도, 땅, 칸, 별을 정한다`() {
        val game = emptyGame()
        val here = questMap(game.copy(state = game.state.copy(stage = 165, cleared = setOf(140, 160))))
        assertEquals(1, here.difficulty)
        assertEquals(2, here.land)
        assertEquals(5, here.step)
        assertEquals(listOf(true, true, false, false, false, false), here.cleared)
    }

    @Test
    fun `앞을 막은 까닭의 코드를 고른다`() {
        val fighting = emptyGame().copy(lineup = listOf(dawn.desktop.game.CastMember("x")))
        assertEquals(Blocker.NoFighters, blockerOf(emptyGame().copy(lineup = emptyList())))
        assertNull(blockerOf(fighting))
        assertEquals(Blocker.NoTickets, blockerOf(atBoss(0, auto = false)))
        assertEquals(Blocker.AutoOff, blockerOf(atBoss(1, auto = false)))
        assertEquals(Blocker.LostBoss, blockerOf(atBoss(1, lost = true)))
        val weak = atBoss(1, lost = true)
        val untried = weak.state.copy(march = weak.state.march.copy(declined = 35))
        assertEquals(Blocker.LowOdds, blockerOf(weak.copy(state = untried)))
        assertTrue("35" in KoStrings.quest.blocker(Blocker.LowOdds, 35))
        assertEquals(Blocker.WaitingBoss, blockerOf(atBoss(1)))
        val stuck = fighting.state.march.copy(lost = mapOf(Front.Stage to 1L))
        assertEquals(Blocker.Stuck, blockerOf(fighting.copy(state = fighting.state.copy(march = stuck))))
        val throne = fighting.state.copy(stage = 120, cleared = setOf(120))
        assertEquals(Blocker.Throne, blockerOf(fighting.copy(state = throne)))
    }

    @Test
    fun `직접 도전은 지역 보스 앞에서 도전권이 있을 때만 누른다`() {
        assertTrue(canChallenge(atBoss(1, auto = false)))
        assertFalse(canChallenge(atBoss(0)))
        assertFalse(canChallenge(emptyGame()))
    }

    @Test
    fun `다시 잡을 보스는 이긴 보스이고 증표 수를 보인다`() {
        val game = lateGame().copy(lineup = listOf(dawn.desktop.game.CastMember("x")))
        val boss = game.content.landBosses.first()
        val state = game.state.copy(tickets = 0, slain = setOf(boss), bossTokens = mapOf(boss to 3))
        val row = rematchRows(game.copy(state = state), KoStrings).single()
        assertEquals(boss, row.boss)
        assertTrue("3" in row.detail)
        assertFalse(row.enabled)
        assertTrue(rematchRows(game.copy(state = state.copy(tickets = 1)), KoStrings).single().enabled)
    }

    @Test
    fun `새 땅의 이름과 이야기는 세 언어로 나오고 만든 땅은 다른 언어에서 번호로 부른다`() {
        val assets = emptyGame().assets
        val written =
            assets.expedition.world.lands.values
                .first()
        for (text in listOf(EnStrings, JaStrings)) {
            val names = assets.names(text.locale.language)
            val land = assertNotNull(names.lands[written.id])
            assertTrue(land.name != written.name && land.story.size == 3, land.name)
        }
    }

    @Test
    fun `만든 땅의 이름과 이야기와 소문은 영어와 일본어에서도 나온다`() {
        val game = emptyGame()
        val content = game.assets.expedition.world
        var progress = WorldProgress()
        var world = startWorld(1, content, progress)
        repeat(40) {
            progress =
                progress.copy(
                    clearedLands = world.lands.map { land -> land.id }.toSet(),
                    species = 48,
                    facilityLevels = 80,
                    towerFloors = 100,
                    days = it * 100,
                )
            world = advanceWorld(world, progress, content, 1)
        }
        val open = world.lands.last()
        assertTrue(open.id !in content.lands)
        val view = game.copy(state = game.state.copy(world = world, clearedLands = progress.clearedLands - open.id))
        for (text in listOf(EnStrings, JaStrings)) {
            val land = assertNotNull(openLand(view, text))
            val number = open.id.substringAfterLast('-')
            assertTrue(land.name != text.quest.generatedLand(number), land.name)
            assertEquals(3, land.story.size, text.locale.language)
            val rumors = rumorLines(view, text)
            assertEquals(world.rumors.size, rumors.size)
            val legends = legendLines(view, text)
            assertEquals(world.legends.size, legends.size)
            val shown = land.story + land.name + rumors + legends
            assertTrue(shown.none { line -> line.any { c -> c in '가'..'힣' } || '{' in line }, "$shown")
        }
    }

    @Test
    fun `모험의 모든 칸에 세 언어의 설명이 있다`() {
        for (game in listOf(emptyGame(), earlyGame(), lateGame())) {
            for (text in listOf(KoStrings, EnStrings, JaStrings)) {
                val rows = adventureRows(game, text)
                assertEquals(QuestPage.entries.filter { it.adventure }, rows.map { it.page })
                assertTrue(rows.all { it.title.isNotBlank() && it.caption.isNotBlank() })
            }
        }
    }

    @Test
    fun `업적과 칭호는 받은 것만 달성으로 보인다`() {
        val game = emptyGame()
        val state = game.state.copy(claimed = setOf("FirstMidBoss"), abyss = 20, clearedLands = setOf("land-9"))
        val view = game.copy(state = state)
        assertEquals(listOf(true, false), achievementRows(view, KoStrings).take(2).map { it.done })
        assertEquals(19, achievementRows(view, KoStrings).size)
        assertEquals(
            listOf("첫 중간보스", "새 땅 9의 해방자", "심연 10층", "심연 20층"),
            titleRows(view, KoStrings),
        )
    }
}
