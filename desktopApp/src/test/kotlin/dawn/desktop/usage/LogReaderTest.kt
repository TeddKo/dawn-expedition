package dawn.desktop.usage

import java.nio.file.Path
import kotlin.io.path.appendText
import kotlin.io.path.createTempFile
import kotlin.io.path.deleteExisting
import kotlin.io.path.fileSize
import kotlin.io.path.writeText
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LogReaderTest {
    private val file: Path = createTempFile()

    @AfterTest
    fun cleanUp() {
        file.deleteExisting()
    }

    private fun read(
        from: Long,
        vararg marks: String,
    ): Pair<List<String>, Long> {
        val lines = mutableListOf<String>()
        val next =
            readLines(file, from, LineMarks(*marks)) { bytes, start, end ->
                lines +=
                    bytes.decodeToString(start, end)
            }
        return lines to next
    }

    @Test
    fun `덜 쓰인 마지막 줄은 다음에 다시 읽는다`() {
        file.writeText("하나\n둘")
        val (lines, next) = read(0, "하나", "둘셋")
        assertEquals(listOf("하나"), lines)
        assertEquals(7, next)
        file.appendText("셋\n")
        assertEquals(listOf("둘셋"), read(next, "하나", "둘셋").first)
    }

    @Test
    fun `읽기 단위보다 긴 줄도 한 줄로 읽는다`() {
        val long = "a".repeat(200_000)
        file.writeText("$long\n끝\n")
        assertEquals(listOf(long, "끝"), read(0, "aaaa", "끝").first)
    }

    @Test
    fun `표시가 있는 줄만 한 번씩 전달하고 끝까지 읽은 위치를 돌려준다`() {
        file.writeText("usage 앞 usage\n없음\n\n뒤 token_count\nusag\n")
        val (lines, next) = read(0, "usage", "token_count")
        assertEquals(listOf("usage 앞 usage", "뒤 token_count"), lines)
        assertEquals(file.fileSize(), next)
    }

    @Test
    fun `읽기 단위의 경계 어디에 걸려도 한 줄씩 나눠 찾은 결과와 같다`() {
        val random = Random(7)
        val marks = arrayOf("abca", "bcab_long", "caba")
        val text =
            buildString {
                repeat(400_000) { append("abc_\n"[if (random.nextInt(60) == 0) 4 else random.nextInt(4)]) }
                append('\n')
            }
        file.writeText(text)
        val expected = text.lines().filter { line -> marks.any { it in line } }
        assertEquals(expected, read(0, *marks).first)
    }
}
