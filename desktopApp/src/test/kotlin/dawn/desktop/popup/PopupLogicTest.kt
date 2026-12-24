package dawn.desktop.popup

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PopupLogicTest {
    private val size = IntSize(360, 520)

    @Test
    fun `누른 곳 가운데에 맞추고 화면 안에 둔다`() {
        val mac = IntRect(0, 25, 1440, 900)
        assertEquals(IntOffset(520, 33), popupOffset(IntOffset(700, 10), mac, size))
        assertEquals(IntOffset(1072, 33), popupOffset(IntOffset(1430, 10), mac, size))
    }

    @Test
    fun `작업 표시줄이 아래면 위로 연다`() {
        val windows = IntRect(0, 0, 1920, 1040)
        assertEquals(IntOffset(1552, 512), popupOffset(IntOffset(1900, 1060), windows, size))
    }

    @Test
    fun `왼쪽 보조 모니터의 음수 좌표를 지킨다`() {
        val left = IntRect(-1920, 25, 0, 1080)
        assertEquals(IntOffset(-1912, 33), popupOffset(IntOffset(-1915, 5), left, size))
    }

    @Test
    fun `화면이 팝업보다 작으면 왼쪽 위를 맞춘다`() {
        val tiny = IntRect(0, 0, 300, 400)
        assertEquals(IntOffset(8, 8), popupOffset(IntOffset(290, 390), tiny, size))
    }

    @Test
    fun `작업 영역보다 큰 팝업은 높이를 줄인다`() {
        val tall = IntSize(360, 600)
        assertEquals(600, popupBounds(IntOffset(700, 10), IntRect(0, 25, 1440, 900), tall).height)
        assertEquals(IntRect(520, 8, 880, 492), popupBounds(IntOffset(700, 10), IntRect(0, 0, 1440, 500), tall))
    }

    @Test
    fun `포커스를 잃어 막 닫힌 팝업을 같은 클릭으로 다시 열지 않는다`() {
        assertFalse(shouldOpenOnClick(1_100, visible = false, lastHiddenMs = 1_000))
        assertTrue(shouldOpenOnClick(1_300, visible = false, lastHiddenMs = 1_000))
        assertTrue(shouldOpenOnClick(0, visible = false, lastHiddenMs = null))
        assertFalse(shouldOpenOnClick(5_000, visible = true, lastHiddenMs = 1_000))
    }
}
