package dawn.desktop.ui

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** 읽을 때마다 1초 지나 방금 나타난 단추의 누름도 받는 시계. */
fun tickingClock(): () -> Long {
    var now = 0L
    return {
        now += 1_000
        now
    }
}

/** SwiftUI에 넘기는 항목을 이름으로 찾아 누르는 화면. 빈 장면 생성은 장면 비트맵에 필요한 그래픽 구현의 등록. */
class NativeScene(
    clock: () -> Long = tickingClock(),
    content: @Composable () -> Unit,
) : AutoCloseable {
    val pushed = mutableListOf<NodeJson>()
    private val frames = BroadcastFrameClock()
    private val scope = CoroutineScope(Job() + Dispatchers.Unconfined + frames)
    private val recomposer = Recomposer(scope.coroutineContext)
    private val tree = NodeTree { pushed += it.root }
    private val composition = Composition(NodeApplier(tree), recomposer)

    init {
        ImageComposeScene(1, 1).close()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
        composition.setContent {
            CompositionLocalProvider(LocalUiStyle provides UiStyle.Mac, LocalClickClock provides clock) { content() }
        }
        settle()
    }

    fun settle() =
        repeat(5) {
            Snapshot.sendApplyNotifications()
            frames.sendFrame(0)
        }

    /** 밖에서 바꾼 상태를 다시 그려 받음. */
    fun redraw() {
        settle()
        tree.resend()
    }

    fun all(): List<NodeJson> = flat(pushed.last())

    fun find(label: String): NodeJson? = all().firstOrNull { it.data.label == label }

    fun node(label: String): NodeJson = checkNotNull(find(label)) { "이름이 없음: $label" }

    /** 입력칸에 [value]를 입력. 제목과 이름이 같은 칸이 있어 종류로 찾음. */
    fun type(value: String) {
        tree.act(all().single { it.data.kind == NodeKind.Field }.id, value)
        settle()
        tree.resend()
    }

    /** 나눔 단추의 [index]번 고르기. */
    fun segment(index: Int) {
        tree.act(all().single { it.data.kind == NodeKind.Segmented && it.data.options.isNotEmpty() }.id, "$index")
        settle()
        tree.resend()
    }

    fun act(
        label: String,
        value: String = "",
    ) {
        tree.act(node(label).id, value)
        settle()
        tree.resend()
    }

    private fun flat(node: NodeJson): List<NodeJson> = listOf(node) + node.children.flatMap(::flat)

    override fun close() {
        composition.dispose()
        recomposer.cancel()
        scope.cancel()
    }
}
