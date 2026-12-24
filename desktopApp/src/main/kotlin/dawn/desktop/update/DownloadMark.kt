package dawn.desktop.update

import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.Locale

private const val SECOND = 1000L

/**
 * 브라우저가 내려받은 파일에 다는 것과 같은 표시. JVM이 만든 파일에는 없어 운영체제의 검사가 건너뛰어짐.
 *
 * macOS는 `com.apple.quarantine` 속성, Windows는 `Zone.Identifier` 스트림. 달지 못하면 [IOException].
 */
internal fun markDownloaded(
    file: Path,
    from: String,
) {
    if (System.getProperty("os.name").startsWith("Windows")) {
        val stream = File("$file:Zone.Identifier")
        stream.writeText("[ZoneTransfer]\r\nZoneId=3\r\nHostUrl=$from\r\n")
        if ("ZoneId=3" !in stream.readText()) throw IOException("표시가 남지 않음")
    } else {
        val value = String.format(Locale.ROOT, "0083;%08x;DawnExpedition;", System.currentTimeMillis() / SECOND)
        val command = listOf("/usr/bin/xattr", "-w", "com.apple.quarantine", value, file.toString())
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = process.inputStream.readAllBytes().decodeToString()
        if (process.waitFor() != 0) throw IOException(output)
    }
}
