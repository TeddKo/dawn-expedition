package dawn.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** 이름으로 찾아 누르고 키를 보내는 화면 밖 장면. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ControlScene(
    size: IntSize,
    clock: () -> Long = tickingClock(),
    content: @Composable () -> Unit,
) : AutoCloseable {
    private val scene =
        ImageComposeScene(size.width, size.height) {
            CompositionLocalProvider(LocalClickClock provides clock) { content() }
        }
    private var time = 0L

    /** 배치와 입력에는 필요 없는 래스터 작업을 빈 클립으로 건너뛰기 위한 장면의 캔버스. */
    private val canvas =
        (
            ImageComposeScene::class.java
                .getDeclaredField("surface")
                .apply { isAccessible = true }
                .get(scene) as Surface
        ).canvas

    init {
        hide()
        settle()
    }

    /** 더 그릴 것이 없을 때까지의 진행과 그린 장수. 끝나지 않는 움직임은 [MAX_FRAMES]장에서 멈춤. */
    fun settle(): Int {
        var frames = 0
        do {
            step()
            frames++
        } while (frames < MAX_FRAMES && scene.hasInvalidations())
        return frames
    }

    fun png(): ByteArray {
        settle()
        canvas.restore()
        val image = scene.render(time * 1_000_000)
        hide()
        return checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes
    }

    private fun hide() {
        canvas.save()
        canvas.clipRect(Rect.makeWH(0f, 0f))
    }

    fun nodes(): List<SemanticsNode> = scene.semanticsOwners.flatMap { all(it.rootSemanticsNode) }

    fun find(name: String): SemanticsNode? = nodes().firstOrNull { name in names(it) }

    private fun names(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .map { it.text }

    fun node(name: String): SemanticsNode = checkNotNull(find(name)) { "이름이 없음: $name" }

    fun click(name: String) = clickAt(node(name).boundsInWindow.center)

    /** 같은 이름 가운데 맨 위에 뜬 것, 곧 열린 목록의 항목 누름. */
    fun choose(name: String) = clickAt(nodes().last { name in names(it) }.boundsInWindow.center)

    /** 이름과 스위치가 한 줄인 항목의 오른쪽 끝 누름. */
    fun toggle(name: String) {
        val box = node(name).boundsInWindow
        clickAt(Offset(box.right - 20f, box.center.y))
    }

    private fun clickAt(at: Offset) {
        waitForClickGate()
        listOf(PointerEventType.Move, PointerEventType.Press, PointerEventType.Release).forEach {
            scene.sendPointerEvent(it, at, timeMillis = time)
            step()
        }
        lastClick = System.nanoTime()
        settle()
    }

    fun drag(
        name: String,
        by: Offset,
    ) {
        val from = node(name).boundsInWindow.center
        scene.sendPointerEvent(PointerEventType.Move, from, timeMillis = time)
        step()
        scene.sendPointerEvent(PointerEventType.Press, from, timeMillis = time)
        step()
        (1..20).forEach {
            scene.sendPointerEvent(PointerEventType.Move, from + by * (it / 20f), timeMillis = time)
            step()
        }
        scene.sendPointerEvent(PointerEventType.Release, from + by, timeMillis = time)
        settle()
    }

    /** 아무것도 없는 곳으로 마우스 이동. */
    fun leave() {
        scene.sendPointerEvent(PointerEventType.Move, Offset(350f, 310f), timeMillis = time)
        settle()
    }

    /** 위에서 아래로 마우스를 옮기며 바퀴 굴림. */
    fun hoverAndScroll() =
        (1..20).forEach {
            val at = Offset(180f, it * 20f)
            scene.sendPointerEvent(PointerEventType.Move, at, timeMillis = time)
            step()
            scene.sendPointerEvent(PointerEventType.Scroll, at, scrollDelta = Offset(0f, 1f), timeMillis = time)
            step()
        }

    fun focus(name: String) {
        checkNotNull(node(name).config[SemanticsActions.RequestFocus].action).invoke()
        settle()
    }

    /** 화면이 키를 사용했으면 true. false면 창의 키 처리까지 전달될 키. */
    fun press(
        key: Key,
        meta: Boolean = false,
        ctrl: Boolean = false,
    ): Boolean {
        waitForClickGate()
        val down = KeyEvent(key, KeyEventType.KeyDown, isMetaPressed = meta, isCtrlPressed = ctrl)
        val used = scene.sendKeyEvent(down)
        step()
        scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        lastClick = System.nanoTime()
        settle()
        return used
    }

    fun keyDown(key: Key) = KeyEvent(key, KeyEventType.KeyDown)

    override fun close() = scene.close()

    /** HIG 단추가 실제 시계로 300밀리초 안의 연속 누름을 버리는 데 대한 대기. */
    private fun waitForClickGate() {
        val passed = (System.nanoTime() - lastClick) / 1_000_000
        if (passed < CLICK_GATE) Thread.sleep(CLICK_GATE - passed)
    }

    private fun step() {
        scene.render(time * 1_000_000)
        time += 50
    }

    private fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)

    private companion object {
        const val MAX_FRAMES = 20
        const val CLICK_GATE = 350L

        /** 마지막으로 누른 시각. 장면이 바뀌어도 이어지는 값. */
        var lastClick = System.nanoTime() - CLICK_GATE * 1_000_000
    }
}
