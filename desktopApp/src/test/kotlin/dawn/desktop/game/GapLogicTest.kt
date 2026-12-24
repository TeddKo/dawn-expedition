package dawn.desktop.game

import dawn.core.game.BuyGear
import dawn.core.game.CraftFromTokens
import dawn.core.game.Equip
import dawn.core.game.GetWorkTool
import dawn.core.game.Grade
import dawn.core.game.Melt
import dawn.core.game.RefineStones
import dawn.core.game.Sell
import dawn.core.game.SetSpending
import dawn.core.game.Sink
import dawn.core.game.Slot
import dawn.desktop.bag.gearActions
import dawn.desktop.bag.refineActions
import dawn.desktop.bag.shopActions
import dawn.desktop.bag.tokenActions
import dawn.desktop.bag.tokenBosses
import dawn.desktop.text.KoStrings
import dawn.desktop.village.sharePicks
import dawn.desktop.village.toolActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GapLogicTest {
    @Test
    fun `착용한 장비에는 착용과 팔기와 분해를 두지 않는다`() {
        val commands = gearActions(earlyGame(), 1, KoStrings, VIEW_NOW).map { it.command }
        assertTrue(commands.none { it is Equip || it is Sell || it is Melt }, "$commands")
    }

    @Test
    fun `상점의 장비는 누른 시각을 넣어 산다`() {
        val offers = shopActions(earlyGame(), KoStrings, VIEW_NOW)
        assertTrue(offers.isNotEmpty())
        val command = offers.first().command as BuyGear
        assertEquals(VIEW_NOW + 5, (command.stamped(VIEW_NOW + 5, 0) as BuyGear).now)
    }

    @Test
    fun `증표가 있는 보스로만 여섯 부위의 영웅과 전설을 만든다`() {
        val game = lateGame()
        assertEquals(emptyList(), tokenBosses(game, KoStrings))
        val boss = game.content.landBosses.first()
        val rich = game.copy(state = game.state.copy(bossTokens = mapOf(boss to 12), bag = emptyMap()))
        assertEquals(listOf(boss), tokenBosses(rich, KoStrings).map { it.first })
        val actions = tokenActions(rich, boss, Grade.Epic, KoStrings)
        assertEquals(6, actions.size)
        assertTrue(actions.all { it.enabled })
        assertEquals(CraftFromTokens(boss, Slot.Weapon, Grade.Epic), actions.first().command)
        assertTrue(tokenActions(rich, boss, Grade.Legendary, KoStrings).none { it.enabled })
    }

    @Test
    fun `강화석 정제는 한 개, 다섯 개, 스무 개`() {
        val counts = refineActions(earlyGame(), KoStrings).map { (it.command as RefineStones).count }
        assertEquals(listOf(1, 5, 20), counts)
    }

    @Test
    fun `작업 도구는 일마다 있는 단계만 사기와 만들기`() {
        val actions = toolActions(earlyGame(), 0, KoStrings)
        val commands = actions.map { it.command as GetWorkTool }
        assertTrue(commands.isNotEmpty() && commands.any { it.craft } && commands.any { !it.craft })
        assertEquals(commands.map { it.tier }.distinct(), (1..commands.maxOf { it.tier }).toList())
    }

    @Test
    fun `배분 비율은 남은 몫까지만 고른다`() {
        val game = earlyGame()
        val split = mapOf(Sink.Training to 0.5, Sink.Equipment to 0.3, Sink.Village to 0.2, Sink.Supplies to 0.0)
        val picks = sharePicks(game.copy(state = game.state.copy(split = split)), KoStrings)
        assertEquals(Sink.entries.size, picks.size)
        assertEquals("50%", picks[0].options[picks[0].selected])
        assertEquals("50%", picks[0].options.last())
        assertEquals("0%", picks[3].options.last())
        val command = picks[0].chosen(picks[0].ids.first()) as SetSpending
        assertEquals(0.0, command.split.getValue(Sink.Training))
        assertEquals(0.3, command.split.getValue(Sink.Equipment))
    }
}
