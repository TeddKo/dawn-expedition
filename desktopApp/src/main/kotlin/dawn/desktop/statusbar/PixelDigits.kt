package dawn.desktop.statusbar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

private const val DOT = 3f
private const val GAP = 1

private val glyphs =
    mapOf(
        '0' to "###|#.#|#.#|#.#|###",
        '1' to ".#.|##.|.#.|.#.|###",
        '2' to "###|..#|###|#..|###",
        '3' to "###|..#|###|..#|###",
        '4' to "#.#|#.#|###|..#|..#",
        '5' to "###|#..|###|..#|###",
        '6' to "###|#..|###|#.#|###",
        '7' to "###|..#|..#|..#|..#",
        '8' to "###|#.#|###|#.#|###",
        '9' to "###|#.#|###|..#|###",
        '+' to "...|.#.|###|.#.|...",
        '%' to "#.#|..#|.#.|#..|#.#",
        ':' to ".|#|.|#|.",
        'D' to "##.|#.#|#.#|#.#|##.",
        'K' to "#.#|##.|#..|##.|#.#",
        'M' to "#...#|##.##|#.#.#|#...#|#...#",
    )

/** 네 자리까지는 그대로, 그 위는 K와 M. */
internal fun amountText(amount: Long): String =
    when {
        amount < 10_000 -> amount.toString()
        amount < 10_000_000 -> "${amount / 1_000}K"
        else -> "${amount / 1_000_000}M"
    }

internal fun percentText(percent: Int?): String = percent?.let { "${it.coerceIn(0, 100)}%" }.orEmpty()

internal fun DrawScope.drawPixelText(
    text: String,
    left: Int,
    top: Int,
    color: Color,
    dot: Float = DOT,
    // 테두리용으로 점마다 양옆이나 위아래로 넓히는 폭.
    spread: Offset = Offset.Zero,
) {
    var x = left.toFloat()
    val size = Size(dot + 2 * spread.x, dot + 2 * spread.y)
    text.forEach { char ->
        val rows = glyphs.getValue(char).split('|')
        rows.forEachIndexed { row, dots ->
            dots.forEachIndexed { column, mark ->
                if (mark == '#') drawRect(color, Offset(x + column * dot, top + row * dot) - spread, size)
            }
        }
        x += (rows.first().length + GAP) * dot
    }
}
