package dawn.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dawn.core.game.AssignJob
import dawn.core.game.GameCommand
import dawn.desktop.game.PickRow
import dawn.desktop.team.PickUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PickRowTest {
    private fun pick(vararg ids: Int) = PickUi("일꾼", ids.map { "마물 $it" }, 0, ids.map { AssignJob(it, "광산") })

    @Test
    fun `선택지가 바뀌면 옛 메뉴의 고르기는 버린다`() {
        var shown by mutableStateOf(pick(1, 2, 3))
        val played = mutableListOf<GameCommand>()
        NativeScene { PickRow(shown) { played += it } }.use { scene ->
            val before = scene.node("일꾼").id
            shown = pick(1, 3)
            scene.redraw()

            assertNotEquals(before, scene.node("일꾼").id)
            scene.act("일꾼", "1")
            assertEquals(listOf<GameCommand>(AssignJob(3, "광산")), played)
        }
    }
}
