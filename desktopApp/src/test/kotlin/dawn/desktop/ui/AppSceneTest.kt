package dawn.desktop.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val WAIT_MILLIS = 600L

class AppSceneTest {
    private val drawn = CopyOnWriteArrayList<Int>()

    @Test
    fun `Windows 장면은 그릴 때 프레임이 흐르고 화면에서 빠지면 멈춘다`() {
        var shown by mutableStateOf(true)
        ControlScene(IntSize(360, 200)) {
            AppTheme(dark = false) { if (shown) AppScene("숲길에서 사냥 중", true) { drawn += it } }
        }.use { scene ->
            assertNotNull(scene.find("숲길에서 사냥 중"))
            Thread.sleep(WAIT_MILLIS)
            scene.png()
            assertTrue(drawn.last() > drawn.first(), "$drawn")
            shown = false
            scene.settle()
            drawn.clear()
            Thread.sleep(WAIT_MILLIS)
            scene.png()
            assertEquals(emptyList(), drawn.toList())
        }
    }

    @Test
    fun `Mac 장면은 항목을 두고 픽셀을 따로 보내며 화면에서 빠지면 멈춘다`() {
        var shown by mutableStateOf(true)
        val sent = CopyOnWriteArrayList<Int>()
        NativeScene {
            CompositionLocalProvider(LocalSceneSink provides { sent += it.size }) {
                if (shown) AppScene("야영지에서 정비 중", true) {}
            }
        }.use { scene ->
            assertEquals(NodeKind.Scene, scene.node("야영지에서 정비 중").data.kind)
            Thread.sleep(WAIT_MILLIS)
            assertTrue(sent.size > 2, "${sent.size}")
            assertTrue(sent.all { it == SCENE_WIDTH * SCENE_HEIGHT * 4 })
            shown = false
            scene.settle()
            val before = sent.size
            Thread.sleep(WAIT_MILLIS)
            assertEquals(before, sent.size)
        }
    }

    @Test
    fun `모습이 같은 프레임은 다시 그리거나 보내지 않는다`() {
        val sent = CopyOnWriteArrayList<Int>()
        NativeScene {
            CompositionLocalProvider(LocalSceneSink provides { sent += it.size }) {
                AppScene("등불 마을에서 쉬는 중", true, look = { 0 }) { drawn += it }
            }
        }.use {
            Thread.sleep(WAIT_MILLIS)
            assertEquals(1, sent.size)
            assertEquals(1, drawn.size)
        }
    }

    @Test
    fun `멈춘 장면은 한 장만 보낸다`() {
        val sent = CopyOnWriteArrayList<Int>()
        NativeScene {
            CompositionLocalProvider(LocalSceneSink provides { sent += it.size }) {
                AppScene("등불 마을에서 쉬는 중", false) { drawn += it }
            }
        }.use {
            Thread.sleep(WAIT_MILLIS)
            assertEquals(1, sent.size)
            assertEquals(listOf(SCENE_STILL_FRAME), drawn.toList())
        }
    }
}
