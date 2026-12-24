package dawn.desktop.ui

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import kotlinx.serialization.Serializable

/** SwiftUI가 그리는 항목의 종류. */
enum class NodeKind {
    Root,
    Screen,
    Header,
    Footer,
    Row,
    Group,
    Text,
    Line,
    Scene,
    LimitRow,
    RingRow,
    ValueRow,
    Note,
    NavRow,
    Button,
    TextButton,
    Icon,
    MenuButton,
    Switch,
    Reorder,
    Segmented,
    Tabs,
    Menu,
    Slider,
    Field,
    Choice,
    Map,
    More,
    Banner,
}

/** 항목 하나의 내용. 종류에 따라 쓰는 값만 채움. */
@Serializable
data class NodeData(
    val kind: NodeKind,
    val label: String = "",
    val text: String = "",
    val detail: String = "",
    val time: String = "",
    val help: String = "",
    val monogram: String = "",
    val on: Boolean = false,
    val enabled: Boolean = true,
    val options: List<String> = emptyList(),
    val selected: Int = 0,
    val value: Double = 0.0,
    val from: Double = 0.0,
    val to: Double = 1.0,
    val step: Double = 0.0,
    val mark: Double = -1.0,
    val tone: String = "",
    /** base64 PNG. 줄과 배너는 첫째, 지도는 칸마다 하나이고 그림이 없는 칸은 빈 글. */
    val pictures: List<String> = emptyList(),
)

/** SwiftUI에 보내는 항목과 그 안의 항목. */
@Serializable
data class NodeJson(
    val id: Int,
    val data: NodeData,
    val children: List<NodeJson>,
)

/** SwiftUI에 한 번에 보내는 내용. [handled]는 지금까지 처리한 조작의 수. */
@Serializable
data class NodeFrame(
    val handled: Int,
    val root: NodeJson,
)

/** 화면 함수가 만든 항목. */
internal class UiNode {
    var id = 0
    var data = NodeData(NodeKind.Root)
    var onAction: (String) -> Unit = {}
    val children = mutableListOf<UiNode>()

    fun json(): NodeJson = NodeJson(id, data, children.map { it.json() })

    fun find(id: Int): UiNode? = if (this.id == id) this else children.firstNotNullOfOrNull { it.find(id) }
}

/** 항목 전체. 보이는 것이 바뀌면 [push]로 전달. */
internal class NodeTree(
    private val push: (NodeFrame) -> Unit,
) {
    val root = UiNode()
    private var lastId = 0
    private var handled = 0
    private var last: NodeJson? = null

    fun nextId(): Int = ++lastId

    fun changed() {
        val json = root.json()
        if (json == last) return
        last = json
        push(NodeFrame(handled, json))
    }

    /** 사용자의 조작을 항목에 전달. 결과가 화면에 반영된 뒤 [resend] 호출 필요. */
    fun act(
        id: Int,
        value: String,
    ) {
        handled++
        root.find(id)?.onAction?.invoke(value)
    }

    /** 거절된 조작이면 SwiftUI가 먼저 바꿔 보인 값을 되돌리도록, 바뀐 것이 없어도 지금 값을 전달. */
    fun resend() = push(NodeFrame(handled, root.json().also { last = it }))
}

/** 화면 함수의 결과를 [NodeTree]에 적용. */
internal class NodeApplier(
    private val tree: NodeTree,
) : AbstractApplier<UiNode>(tree.root) {
    override fun insertTopDown(
        index: Int,
        instance: UiNode,
    ) = Unit

    override fun insertBottomUp(
        index: Int,
        instance: UiNode,
    ) {
        instance.id = tree.nextId()
        current.children.add(index, instance)
    }

    override fun remove(
        index: Int,
        count: Int,
    ) = current.children.remove(index, count)

    override fun move(
        from: Int,
        to: Int,
        count: Int,
    ) = current.children.move(from, to, count)

    override fun onClear() = root.children.clear()

    override fun onEndChanges() = tree.changed()
}

/** SwiftUI가 그릴 항목 하나를 추가. */
@Composable
internal fun NativeNode(
    data: NodeData,
    onAction: (String) -> Unit = {},
    content: @Composable () -> Unit = {},
) = ComposeNode<UiNode, NodeApplier>(
    factory = ::UiNode,
    update = {
        set(data) { this.data = it }
        set(onAction) { this.onAction = it }
    },
    content = content,
)
