package dawn.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class ControlSceneTest {
    private val size = IntSize(100, 40)

    @Test
    fun `바뀔 것이 없으면 한 장만 그리고 멈춘다`() =
        ControlScene(size) { AppTheme(dark = false) { AppText("그대로") } }.use {
            assertEquals(1, it.settle())
        }

    @Test
    fun `움직임이 있으면 끝날 때까지 그린다`() {
        var target by mutableStateOf(0f)
        var value = 0f
        ControlScene(size) {
            value = animateFloatAsState(target, tween(300)).value
        }.use {
            target = 1f
            it.settle()
            assertEquals(1f, value)
        }
    }
}
