package dawn.desktop.usage

import java.io.RandomAccessFile
import java.nio.file.Path

private const val CHUNK = 1 shl 16
private const val NEWLINE = '\n'.code.toByte()

/** 읽는 줄의 가장 긴 길이. 토큰을 알리는 줄은 응답 본문을 담아도 1MB 안팎. */
private const val MAX_LINE = 16 shl 20

/**
 * 읽을 줄을 고르는 표시. 줄바꿈이 없는 글자열만 사용.
 *
 * 모든 바이트를 보지 않도록, 표시에 없는 글자를 만나면 가장 짧은 표시의 길이만큼 건너뜀(호스풀 탐색).
 */
class LineMarks(
    vararg marks: String,
) {
    private val marks = marks.map { it.encodeToByteArray() }
    private val width = this.marks.minOf { it.size }
    private val skips =
        IntArray(256) { width }.also { skips ->
            for (mark in this.marks) {
                for (i in 0 until width - 1) {
                    val byte = mark[i].toInt() and 0xFF
                    skips[byte] = minOf(skips[byte], width - 1 - i)
                }
            }
        }

    /** 표시의 `width`번째 바이트로 나오는 값인지 여부. 아니면 표시와 비교하지 않고 건너뜀. */
    private val ends =
        BooleanArray(256).also { ends -> for (mark in this.marks) ends[mark[width - 1].toInt() and 0xFF] = true }

    /** `from`부터 `end` 앞까지에서 처음 나오는 표시의 위치. 없으면 -1. */
    fun find(
        bytes: ByteArray,
        from: Int,
        end: Int,
    ): Int {
        val skips = skips
        val ends = ends
        var at = from + width - 1
        while (at < end) {
            val byte = bytes[at].toInt() and 0xFF
            if (ends[byte] && marks.any { bytes.startsWith(it, at - width + 1, end) }) return at - width + 1
            at += skips[byte]
        }
        return -1
    }

    private fun ByteArray.startsWith(
        mark: ByteArray,
        at: Int,
        end: Int,
    ): Boolean {
        if (at + mark.size > end) return false
        for (i in mark.indices) if (this[at + i] != mark[i]) return false
        return true
    }
}

/**
 * `from` 위치부터 줄바꿈으로 끝난 줄 가운데 `marks`가 있는 줄을 차례로 전달하고 다음에 읽을 위치를 반환.
 *
 * [MAX_LINE]보다 긴 줄은 끝이 없어도 건너뛰고, 줄 가운데를 가리키는 위치에서는 다음 줄부터 읽음.
 *
 * 전달한 배열은 다음 줄에서 다시 쓰므로 호출 안에서만 사용.
 */
fun readLines(
    file: Path,
    from: Long,
    marks: LineMarks,
    onLine: (bytes: ByteArray, start: Int, end: Int) -> Unit,
): Long =
    RandomAccessFile(file.toFile(), "r").use { input ->
        input.seek(maxOf(from - 1, 0))
        // 앞 바이트가 줄바꿈이 아니면 건너뛰던 긴 줄의 가운데.
        var skipping = from > 0 && input.read() != NEWLINE.toInt()
        var buffer = ByteArray(CHUNK)
        var filled = 0
        var next = from
        while (true) {
            if (filled == buffer.size) {
                if (filled < MAX_LINE) {
                    buffer = buffer.copyOf(minOf(filled * 2, MAX_LINE))
                } else {
                    skipping = true
                    next += filled
                    filled = 0
                }
            }
            val count = input.read(buffer, filled, buffer.size - filled)
            if (count < 0) break
            var old = filled
            filled += count
            if (skipping) {
                var newline = 0
                while (newline < filled && buffer[newline] != NEWLINE) newline++
                val dropped = minOf(newline + 1, filled)
                skipping = newline == filled
                next += dropped
                filled -= dropped
                buffer.copyInto(buffer, 0, dropped, dropped + filled)
                old = 0
            }
            var last = filled - 1
            while (last >= old && buffer[last] != NEWLINE) last--
            if (last < old) continue
            var start = 0
            while (true) {
                val mark = marks.find(buffer, start, last)
                if (mark < 0) break
                var head = mark
                while (head > start && buffer[head - 1] != NEWLINE) head--
                var end = mark
                while (buffer[end] != NEWLINE) end++
                onLine(buffer, head, end)
                start = end + 1
            }
            filled -= last + 1
            buffer.copyInto(buffer, 0, last + 1, last + 1 + filled)
            next += last + 1
        }
        next
    }
