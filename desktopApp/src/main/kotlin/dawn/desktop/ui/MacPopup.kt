package dawn.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

private const val RESEND_MILLIS = 100L

/** 받는 쪽 Decodable이 모든 값을 요구하므로 기본값도 포함하는 형식. */
private val frameJson = Json { encodeDefaults = true }

/** 라이브러리 읽기 실패 기록. 경로에 사용자 이름이 들어가므로 파일 이름과 오류 종류만 사용. */
internal fun loadFailure(
    library: File,
    error: Throwable,
): String = "${library.name} (${error.javaClass.simpleName})"

/** SwiftUI 팝업 라이브러리와의 연결. 네이티브 쪽 이름은 `DawnPopup.swift`에 고정. */
internal object MacPopup {
    /** 열려 있는 팝업이 조작과 닫힘을 받는 곳. */
    val listener = AtomicReference<Listener?>()

    interface Listener {
        fun onAction(
            id: Int,
            value: String,
        )

        fun onClosed()
    }

    /** 라이브러리를 읽었는지 여부. macOS 14보다 낮거나 파일이 없으면 false. */
    val available: Boolean by lazy {
        val folder = System.getProperty("compose.application.resources.dir")
        isMac && folder != null && load(File(folder, "libdawnpopup.dylib"))
    }

    private fun load(library: File): Boolean =
        try {
            System.load(library.absolutePath)
            true
        } catch (error: UnsatisfiedLinkError) {
            System.err.println("SwiftUI 팝업을 열 수 없어 Compose 창을 사용: ${loadFailure(library, error)}")
            false
        }

    external fun open(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        dark: Boolean,
    )

    external fun update(frame: ByteArray)

    external fun setDark(dark: Boolean)

    /** 장면 한 장의 RGBA 픽셀. 항목 JSON과 따로 전달. */
    external fun scene(
        width: Int,
        height: Int,
        pixels: ByteArray,
    )

    external fun close()

    /** 네이티브 스레드에서 부르는 조작 알림. 화면 상태를 다루는 AWT 스레드로 전달. */
    @JvmStatic
    fun onAction(
        id: Int,
        value: ByteArray,
    ) = SwingUtilities.invokeLater { listener.get()?.onAction(id, value.decodeToString()) }

    /** 네이티브 스레드에서 부르는 닫힘 알림. */
    @JvmStatic
    fun onClosed() = SwingUtilities.invokeLater { listener.get()?.onClosed() }
}

/** [content]의 항목을 SwiftUI로 그리는 팝업. Esc나 바깥 클릭으로 닫히면 [onClose] 호출. */
@Composable
internal fun MacPopupWindow(
    position: IntOffset,
    size: IntSize,
    dark: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val parent = rememberCompositionContext()
    val scope = rememberCoroutineScope()
    val shown by rememberUpdatedState(content)
    val close by rememberUpdatedState(onClose)
    DisposableEffect(position) {
        val tree =
            NodeTree { MacPopup.update(frameJson.encodeToString(NodeFrame.serializer(), it).encodeToByteArray()) }
        val listener = PopupListener(tree, scope) { close() }
        MacPopup.listener.set(listener)
        val composition = Composition(NodeApplier(tree), parent)
        composition.setContent { CompositionLocalProvider(LocalUiStyle provides UiStyle.Mac) { shown() } }
        MacPopup.open(position.x, position.y, size.width, size.height, dark)
        onDispose {
            MacPopup.listener.compareAndSet(listener, null)
            composition.dispose()
            MacPopup.close()
        }
    }
    LaunchedEffect(dark) { MacPopup.setDark(dark) }
}

private class PopupListener(
    private val tree: NodeTree,
    private val scope: CoroutineScope,
    private val close: () -> Unit,
) : MacPopup.Listener {
    private var resending: Job? = null

    override fun onAction(
        id: Int,
        value: String,
    ) {
        tree.act(id, value)
        resending?.cancel()
        resending =
            scope.launch {
                delay(RESEND_MILLIS)
                tree.resend()
            }
    }

    override fun onClosed() = close()
}
