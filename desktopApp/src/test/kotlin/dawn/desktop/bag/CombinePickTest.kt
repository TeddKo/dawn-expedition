package dawn.desktop.bag

import dawn.core.game.Combine
import dawn.core.game.Facility
import dawn.core.game.GameCommand
import dawn.core.game.Gear
import dawn.core.game.Grade
import dawn.core.game.Slot
import dawn.desktop.game.GameView
import dawn.desktop.game.emptyGame
import dawn.desktop.game.viewAssets
import dawn.desktop.text.KoStrings
import dawn.desktop.ui.NativeScene
import dawn.desktop.ui.NodeKind
import kotlin.test.Test
import kotlin.test.assertEquals

class CombinePickTest {
    @Test
    fun `합성 재료를 직접 골라 합친다`() {
        val bag = (1..5).associateWith { Gear(it, Slot.Ring, Grade.Common, 0, it * 10.0) }
        val base = emptyGame()
        val game =
            GameView(base.state.copy(bag = bag, gold = 1e12, facilities = mapOf(Facility.Forge to 10)), viewAssets)
        val played = mutableListOf<GameCommand>()
        NativeScene { BagScreen(game, { played += it }) {} }.use { scene ->
            fun row(id: Int) = scene.all().first { "#$id " in it.data.label + " " }

            fun press(id: Int) {
                scene.act(row(id).data.label)
            }
            press(1)
            scene.act(KoStrings.game.pickCombine)
            press(4)
            press(5)
            val combine = scene.all().single { it.data.kind == NodeKind.Note && it.data.text == KoStrings.game.combine }
            scene.act(combine.data.label)
            scene.act(combine.data.label)
            assertEquals(listOf<GameCommand>(Combine(listOf(1, 4, 5))), played)
        }
    }
}
