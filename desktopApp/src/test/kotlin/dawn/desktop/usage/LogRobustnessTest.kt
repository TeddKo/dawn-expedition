package dawn.desktop.usage

import dawn.core.usage.Tool
import kotlinx.coroutines.runBlocking
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import kotlin.io.path.appendText
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

private const val DAY = 24 * 60 * 60_000L
private const val LONG = 20 * (1 shl 20)

class LogRobustnessTest {
    private val folder = Files.createTempDirectory("robust")
    private val now = System.currentTimeMillis()

    private fun lines(file: Path): Pair<List<String>, Long> {
        val read = mutableListOf<String>()
        var from = 0L
        from =
            readLines(file, from, LineMarks("mark")) { bytes, start, end ->
                read +=
                    bytes.decodeToString(start, minOf(end, start + 20))
            }
        return read to from
    }

    @Test
    fun `너무 긴 줄은 건너뛰고 다음 줄을 읽는다`() {
        val file = folder.resolve("a.jsonl")
        file.writeText("mark 1\nmark " + "a".repeat(LONG) + "\nmark 2\n")

        val (read, offset) = lines(file)

        assertEquals(listOf("mark 1", "mark 2"), read)
        assertEquals(Files.size(file), offset)
    }

    @Test
    fun `끝이 없는 긴 줄은 다시 읽지 않고 나중에 끝나면 다음 줄부터 읽는다`() {
        val file = folder.resolve("a.jsonl")
        file.writeText("mark " + "a".repeat(LONG))
        val (_, offset) = lines(file)
        assertEquals(Files.size(file), offset)

        file.appendText("mark tail\nmark 3\n")
        val read = mutableListOf<String>()
        readLines(file, offset, LineMarks("mark")) { bytes, start, end -> read += bytes.decodeToString(start, end) }

        assertEquals(listOf("mark 3"), read)
    }

    private fun claude(
        at: Long,
        tokens: Long,
    ) = """{"type":"assistant","timestamp":"${Instant.ofEpochMilli(at)}","requestId":"r",""" +
        """"message":{"id":"m","model":"x","usage":{"input_tokens":$tokens,"output_tokens":0}}}""" + "\n"

    private fun store(kimi: Path? = null) =
        UsageStore(
            UsageRoots(folder.resolve("claude"), folder.resolve("codex"), kimi),
            folder.resolve("u.json"),
            ZoneOffset.UTC,
        )

    @Test
    fun `본문이 15MiB인 토큰 줄도 센다`() {
        val text = "가".repeat(5 * (1 shl 20))
        val log = folder.resolve("claude").createDirectories().resolve("a.jsonl")
        log.writeText(claude(now, 7).replace("\"id\":\"m\"", "\"id\":\"m\",\"content\":\"$text\""))

        assertEquals(listOf(7L), runBlocking { store().refresh(now) }.events.map { it.tokens })
    }

    @Test
    fun `한 요청이 다음 날까지 이어지면 처음 시각에 가장 큰 값으로 센다`() {
        val midnight = now / DAY * DAY
        val log = folder.resolve("claude").createDirectories().resolve("a.jsonl")
        log.writeText(claude(midnight - 1000, 1_900_000) + claude(midnight + 1000, 2_000_000))

        val event = runBlocking { store().refresh(now) }.events.single()

        assertEquals(midnight - 1000 to 2_000_000L, event.at to event.tokens)
    }

    @Test
    fun `모르는 형식이던 파일은 앱 버전이 바뀌면 처음부터 다시 읽고 두 번 세지 않는다`() {
        val kimi = folder.resolve("kimi")
        val wire = kimi.resolve("sessions/a").createDirectories().resolve("wire.jsonl")

        fun meta(version: String) = """{"type":"metadata","protocol_version":"$version"}""" + "\n"
        val used = """{"type":"usage.record","time":$now,"model":"m","usage":{"inputOther":5,"output":5}}""" + "\n"
        val before = System.getProperty("jpackage.app-version")
        try {
            System.setProperty("jpackage.app-version", "1.0.0")
            wire.writeText(meta("9.0") + used)
            assertEquals(emptyList(), runBlocking { store(kimi).refresh(now) }.events)
            // 새 버전이 읽을 줄 아는 형식이 된 것을 흉내 냄.
            RandomAccessFile(wire.toFile(), "rw").use { it.write(meta("1.0").encodeToByteArray()) }
            assertEquals(emptyList(), runBlocking { store(kimi).refresh(now) }.events)

            System.setProperty("jpackage.app-version", "1.1.0")
            val after = runBlocking { store(kimi).refresh(now) }

            assertEquals(listOf(10L), after.events.map { it.tokens })
            assertEquals(emptySet(), after.unreadable - Tool.Claude)
        } finally {
            if (before ==
                null
            ) {
                System.clearProperty("jpackage.app-version")
            } else {
                System.setProperty("jpackage.app-version", before)
            }
        }
    }
}
