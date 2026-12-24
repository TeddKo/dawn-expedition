package dawn.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val impure =
    Regex(
        """androidx\.|org\.jetbrains\.(compose|skia)|\bjavax?\.|\bSystem\.|\bTimeSource\b""" +
            """|\bMath\.random|\bRandom\.(Default|next)|\.(random|shuffled)\(\)""",
    )

internal fun impureLines(source: String): List<String> = source.lines().filter(impure::containsMatchIn)

class CorePurityTest {
    @Test
    fun `금지한 참조를 찾는다`() {
        val bad =
            listOf(
                "import androidx.compose.ui.Modifier",
                "import java.io.File",
                "val t = System.currentTimeMillis()",
                "Clock.System.now()",
                "Random.nextInt()",
                "Random.Default",
                "monsters.random()",
                "monsters.shuffled()",
            )
        bad.forEach { assertEquals(listOf(it), impureLines(it), it) }
        assertEquals(emptyList(), impureLines("val r = Random(seed)\nr.nextInt()\nmonsters.random(r)"))
    }

    @Test
    fun `commonMain에 금지한 참조가 없다`() {
        val files = File("src/commonMain").walk().filter { it.extension == "kt" }.toList()
        assertTrue(files.isNotEmpty())
        files.forEach { assertEquals(emptyList(), impureLines(it.readText()), it.path) }
    }
}
