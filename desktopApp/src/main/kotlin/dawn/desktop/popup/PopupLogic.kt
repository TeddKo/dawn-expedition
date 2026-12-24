package dawn.desktop.popup

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

private const val REOPEN_GUARD_MILLIS = 250

/** 누른 곳에 붙이되 작업 영역을 벗어나지 않는 팝업의 왼쪽 위 좌표. */
fun popupOffset(
    click: IntOffset,
    workArea: IntRect,
    popup: IntSize,
    margin: Int = 8,
): IntOffset {
    val left = workArea.left + margin
    val top = workArea.top + margin
    val x = (click.x - popup.width / 2).coerceAtMost(workArea.right - popup.width - margin)
    val y = if (click.y < workArea.center.y) top else workArea.bottom - popup.height - margin
    return IntOffset(x.coerceAtLeast(left), y.coerceAtLeast(top))
}

/** 아이콘 클릭으로 팝업을 열지 여부. 같은 클릭이 포커스를 빼앗아 막 닫은 경우는 제외. */
fun shouldOpenOnClick(
    nowMs: Long,
    visible: Boolean,
    lastHiddenMs: Long?,
): Boolean = !visible && (lastHiddenMs == null || nowMs - lastHiddenMs >= REOPEN_GUARD_MILLIS)

/** 작업 영역보다 크지 않게 줄인 팝업의 자리. */
fun popupBounds(
    click: IntOffset,
    workArea: IntRect,
    popup: IntSize,
    margin: Int = 8,
): IntRect {
    val size = IntSize(popup.width, popup.height.coerceAtMost(workArea.height - margin * 2))
    return IntRect(popupOffset(click, workArea, size, margin), size)
}
