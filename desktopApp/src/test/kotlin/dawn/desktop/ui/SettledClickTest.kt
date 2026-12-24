package dawn.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import dawn.core.game.BuyGear
import dawn.core.game.BuyItem
import dawn.core.game.ChoosePath
import dawn.core.game.ChooseTrait
import dawn.core.game.Consumable
import dawn.core.game.GameCommand
import dawn.core.game.Melt
import dawn.core.game.Tidy
import dawn.core.usage.Tool
import dawn.desktop.game.ActionRow
import dawn.desktop.game.ActionUi
import dawn.desktop.text.KoStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SettledClickTest {
    private var now = 0L
    private val played = mutableListOf<GameCommand>()
    private var action by mutableStateOf(row(BuyItem(Consumable.WoodCharm)))

    private fun row(
        command: GameCommand,
        detail: String = "값",
    ) = ActionUi("물건", detail, "사기", true, command)

    @Composable
    private fun Row() = ActionRow(action) { played += it }

    private fun NativeScene.press() = act("물건")

    private fun NativeScene.show(next: ActionUi) {
        action = next
        redraw()
    }

    @Test
    fun `방금 나타났거나 다른 명령으로 바뀐 단추는 잠깐 누름을 받지 않는다`() {
        NativeScene(clock = { now }) { Row() }.use { scene ->
            scene.press()
            assertEquals(emptyList<GameCommand>(), played)
            now += 400
            scene.press()
            scene.press()
            assertEquals(2, played.size, "같은 일은 잇따라 누를 수 있음")

            val before = scene.node("물건").id
            scene.show(row(BuyItem(Consumable.SilverCharm)))
            assertNotEquals(before, scene.node("물건").id)
            scene.press()
            assertEquals(2, played.size)
            now += 399
            scene.press()
            assertEquals(2, played.size)
            now += 1
            scene.press()
            assertEquals(BuyItem(Consumable.SilverCharm), played.last())
        }
    }

    @Test
    fun `때만 달라진 명령은 같은 단추다`() {
        action = row(BuyGear("상인", now = 1))
        NativeScene(clock = { now }) { Row() }.use { scene ->
            val before = scene.node("물건").id
            now += 400
            scene.show(row(BuyGear("상인", now = 2)))
            assertEquals(before, scene.node("물건").id)
            scene.press()
            assertEquals(listOf<GameCommand>(BuyGear("상인", now = 2)), played)
        }
    }

    @Test
    fun `되돌릴 수 없는 일의 확인은 값과 잃는 것을 남기고 두 번 누름을 받지 않는다`() {
        action = row(Melt(3), detail = "희귀 반지 #3")
        NativeScene(clock = { now }) { Row() }.use { scene ->
            now += 400
            scene.press()
            scene.press()
            assertEquals(emptyList<GameCommand>(), played)
            val armed = scene.node("물건").data
            assertEquals(KoStrings.quest.again, armed.text)
            assertTrue("희귀 반지 #3" in armed.detail, armed.detail)
            assertTrue(KoStrings.quest.irreversible in armed.detail, armed.detail)
            now += 400
            scene.press()
            assertEquals(listOf<GameCommand>(Melt(3)), played)
        }
    }

    @Test
    fun `한 번만 바꿀 수 있는 특성과 전직은 두 번 눌러 정한다`() {
        val choices = listOf(ChooseTrait(Tool.Claude, 0, "자애"), ChoosePath(Tool.Claude, 1))
        action = row(choices[0])
        NativeScene(clock = { now }) { Row() }.use { scene ->
            choices.forEach { choice ->
                scene.show(row(choice, detail = "효과"))
                now += 400
                scene.press()
                val armed = scene.node("물건").data
                assertTrue("효과" in armed.detail && KoStrings.quest.confirmChoice in armed.detail, armed.detail)
                now += 400
                scene.press()
                assertEquals(choice, played.last())
            }
        }
    }

    @Test
    fun `알아서 정리는 분해를 되돌릴 수 없음을 알리고 두 번 눌러 실행한다`() {
        assertTrue("되돌릴 수 없" in KoStrings.game.tidyHint, KoStrings.game.tidyHint)
        action = row(Tidy(0), detail = KoStrings.game.tidyHint)
        NativeScene(clock = { now }) { Row() }.use { scene ->
            now += 400
            scene.press()
            assertEquals(emptyList<GameCommand>(), played)
            now += 400
            scene.press()
            assertEquals(listOf<GameCommand>(Tidy(0)), played)
            now += 60_000
            scene.press()
            assertEquals(1, played.size, "실행한 뒤에는 다시 확인부터 받음")
        }
    }

    @Test
    fun `Windows 모양에서도 바뀐 단추는 잠깐 누름을 받지 않는다`() {
        ControlScene(IntSize(360, 200), clock = { now }) { AppTheme(dark = false) { Row() } }.use { scene ->
            now += 400
            scene.click("물건, 사기")
            assertEquals(1, played.size)
            action = row(BuyItem(Consumable.SilverCharm))
            scene.settle()
            scene.click("물건, 사기")
            assertEquals(1, played.size)
            now += 400
            scene.click("물건, 사기")
            assertEquals(2, played.size)
        }
    }
}
