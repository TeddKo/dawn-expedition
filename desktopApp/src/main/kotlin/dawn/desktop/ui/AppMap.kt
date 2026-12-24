package dawn.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

private const val MAP_CIRCLE = 44

/**
 * 차례로 늘어선 땅이나 층. 이긴 곳은 확인 표시, 지금 곳은 채운 동그라미를 이름 앞에 붙임.
 *
 * [pictures]가 있는 칸은 동그라미 안에 그림을, 없는 칸은 이름을 둠. [label]은 전체를 읽어 주는 글.
 */
@Composable
fun AppMap(
    label: String,
    names: List<String>,
    cleared: List<Boolean>,
    current: Int,
    pictures: List<ImageBitmap?>,
) {
    val marked =
        names.mapIndexed { i, name ->
            when {
                i == current -> "●$name"
                cleared[i] -> "✓$name"
                else -> name
            }
        }
    when (LocalUiStyle.current) {
        UiStyle.Mac -> {
            val marks = cleared.joinToString("") { if (it) "1" else "0" }
            val shown = remember(pictures) { pictures.map { it?.let(::pngOf).orEmpty() } }
            NativeNode(
                NodeData(NodeKind.Map, label, text = marks, options = marked, selected = current, pictures = shown),
            )
        }

        UiStyle.Windows -> {
            val colors = LocalWindowsColors.current
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                marked.forEachIndexed { i, name ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(MAP_CIRCLE.dp)
                                .background(colors.card, CircleShape)
                                .border(if (i == current) 3.dp else 1.dp, colors.outline, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            val picture = pictures[i]
                            if (picture == null) {
                                WindowsText(names[i], WindowsType.body)
                            } else {
                                WindowsPicture(picture)
                            }
                        }
                        WindowsText(name, WindowsType.caption)
                    }
                }
            }
        }
    }
}
