package dawn.desktop.popup

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.IntSize
import dawn.desktop.ui.AppMenuPicker
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.UiStyle
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PopupKeyTest {
    @Test
    fun `메뉴가 열려 있으면 Esc는 메뉴만 닫는다`() {
        listOf(UiStyle.Windows).forEach { style ->
            ControlScene(IntSize(360, 520)) {
                AppTheme(dark = false) { AppMenuPicker("도구", "Claude", listOf("Claude", "Codex"), { it }) {} }
            }.use { scene ->
                scene.click("도구")
                assertNotNull(scene.find("Codex"), "$style 열림")
                assertTrue(scene.press(Key.Escape), "$style 첫 Esc는 메뉴가 사용")
                assertNull(scene.find("Codex"), "$style 닫힘")
                assertFalse(scene.press(Key.Escape), "$style 다음 Esc는 창까지 전달")
            }
        }
    }

    @Test
    fun `창에 전달된 Esc는 팝업을 닫는다`() {
        var closed = 0
        ControlScene(IntSize(10, 10)) {}.use { scene ->
            val onKey = closeOnEscape { closed++ }
            assertTrue(onKey(scene.keyDown(Key.Escape)))
            assertFalse(onKey(scene.keyDown(Key.A)))
        }
        kotlin.test.assertEquals(1, closed)
    }
}
