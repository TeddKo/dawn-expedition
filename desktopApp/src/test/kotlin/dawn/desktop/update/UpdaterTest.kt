package dawn.desktop.update

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val DAY = 24 * 60 * 60_000L
private const val NOW = 1_800_000_000_000L
private const val SUFFIX = "-macos-arm64.dmg"
private const val NAME = "DawnExpedition-1.2.0$SUFFIX"

@OptIn(ExperimentalPathApi::class)
class UpdaterTest {
    private val folder: Path = createTempDirectory()
    private val installer = ByteArray(200_000) { (it % 251).toByte() }
    private val answers = mutableMapOf<String, ByteArray>()
    private val requests = mutableListOf<Pair<String, Map<String, String>>>()
    private val opened = mutableListOf<Path>()
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                val headers = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.join() }
                requests += exchange.requestURI.path to headers
                val body = answers[exchange.requestURI.path]
                if (body == null) {
                    exchange.sendResponseHeaders(404, -1)
                } else {
                    exchange.sendResponseHeaders(200, body.size.toLong())
                    exchange.responseBody.write(body)
                }
                exchange.close()
            }
            start()
        }
    private val base = "http://127.0.0.1:${server.address.port}"

    private fun List<String>.join() = joinToString(",")

    @AfterTest
    fun cleanUp() {
        server.stop(0)
        folder.deleteRecursively()
    }

    private fun publish(
        tag: String = "v1.2.0",
        url: String = "$base/download/$NAME",
        sum: String = sha256(installer),
    ) {
        answers["/latest"] =
            """{"tag_name":"$tag","body":"x","assets":[
                {"name":"$NAME","browser_download_url":"$url"},
                {"name":"SHA256SUMS.txt","browser_download_url":"$base/download/SHA256SUMS.txt"}]}
            """.encodeToByteArray()
        answers["/download/$NAME"] = installer
        answers["/download/SHA256SUMS.txt"] = "${"0".repeat(64)}  other.msi\n$sum  $NAME\n".encodeToByteArray()
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun updater(current: String = "1.0.0") =
        Updater(folder, current, SUFFIX, "$base/latest", "$base/download/", open = { opened.add(it) })

    @Test
    fun `배포한 빌드만 GitHub에 묻는다`() {
        // 설치 파일을 직접 만든 빌드, 테스트, 설치 검사에는 표시가 없음.
        assertNull(updateSource(null))
        assertNull(updateSource(""))
        assertEquals(
            "https://api.github.com/repos/TeddKo/dawn-expedition/releases/latest",
            updateSource("github")?.latest,
        )
    }

    @Test
    fun `시험 서버는 이 컴퓨터의 주소만 받는다`() {
        assertEquals(
            UpdateSource("$base/latest", "$base/download/"),
            updateSource(base),
        )
        assertEquals("http://localhost:8000/latest", updateSource("http://localhost:8000")?.latest)
        assertNull(updateSource("https://example.com"))
        assertNull(updateSource("http://127.0.0.1.example.com:8000"))
        assertNull(updateSource("http://localhost@example.com"))
    }

    @Test
    fun `다른 주소에서 저장해 둔 새 버전은 버린다`() {
        publish()
        updater().check(NOW)
        val released = Updater(folder, "1.0.0", SUFFIX, "$base/latest", "https://example.invalid/", open = {})
        assertNull(released.check(NOW + 1))
    }

    @Test
    fun `새 버전을 알리고 사용자 정보 없이 묻는다`() {
        publish()
        assertEquals("1.2.0", updater().check(NOW)?.version)
        val (path, headers) = requests.single()
        assertEquals("/latest", path)
        assertEquals("DawnExpedition", headers["user-agent"])
        assertNull(headers["authorization"])
        assertNull(headers["cookie"])
        assertEquals(emptyList(), opened)
    }

    @Test
    fun `다시 켜도 하루에 한 번만 묻고 찾은 버전은 남는다`() {
        publish()
        updater().check(NOW)
        assertEquals("1.2.0", updater().check(NOW + DAY - 1)?.version)
        assertEquals(1, requests.size)
        updater().check(NOW + DAY)
        assertEquals(2, requests.size)
    }

    @Test
    fun `실패한 확인도 하루 안에는 다시 하지 않는다`() {
        assertNull(updater().check(NOW))
        assertNull(updater().check(NOW + 60_000))
        assertEquals(1, requests.size)
    }

    @Test
    fun `시계가 뒤로 가면 다시 묻는다`() {
        updater().check(NOW)
        updater().check(NOW - 2 * DAY)
        assertEquals(2, requests.size)
    }

    @Test
    fun `같거나 옛 버전, 깨진 답은 알리지 않는다`() {
        publish()
        assertNull(updater("1.2.0").check(NOW))
        assertNull(updater("1.10.0").check(NOW + DAY))
        answers["/latest"] = "<html>".encodeToByteArray()
        assertNull(updater().check(NOW + 2 * DAY))
    }

    @Test
    fun `이미 설치한 버전의 알림은 지운다`() {
        publish()
        updater().check(NOW)
        assertNull(updater("1.2.0").check(NOW + 1))
    }

    @Test
    fun `정한 내려받기 주소가 아니면 알리지 않는다`() {
        publish(url = "http://example.invalid/$NAME")
        assertNull(updater().check(NOW))
    }

    @Test
    fun `SHA-256이 맞는 파일만 연다`() {
        publish()
        val updater = updater()
        val offer = checkNotNull(updater.check(NOW))
        assertEquals(InstallResult.Opened, updater.install(offer))
        assertEquals(listOf(folder.resolve("updates/$NAME")), opened)
        assertContentEquals(installer, opened.single().readBytes())
    }

    @Test
    fun `SHA-256이 다르면 지우고 열지 않는다`() {
        publish(sum = "1".repeat(64))
        val updater = updater()
        assertEquals(InstallResult.Mismatch, updater.install(checkNotNull(updater.check(NOW))))
        assertEquals(emptyList(), opened)
        assertEquals(false, folder.resolve("updates/$NAME").exists())
        assertEquals(false, folder.resolve("updates/$NAME.part").exists())
    }

    @Test
    fun `합계 파일에 이름이 없거나 받지 못하면 열지 않는다`() {
        publish()
        val updater = updater()
        val offer = checkNotNull(updater.check(NOW))
        answers["/download/SHA256SUMS.txt"] = "".encodeToByteArray()
        assertEquals(InstallResult.Failed, updater.install(offer))
        publish()
        answers.remove("/download/$NAME")
        assertEquals(InstallResult.Failed, updater.install(offer))
        assertEquals(emptyList(), opened)
    }

    @Test
    fun `열지 못하면 실패를 알린다`() {
        publish()
        val updater =
            Updater(folder, "1.0.0", SUFFIX, "$base/latest", "$base/download/") {
                throw UnsupportedOperationException()
            }
        assertEquals(InstallResult.Failed, updater.install(checkNotNull(updater.check(NOW))))
    }

    @Test
    fun `남은 파일이 있어도 새로 받는다`() {
        publish()
        val updater = updater()
        val offer = checkNotNull(updater.check(NOW))
        updater.install(offer)
        folder.resolve("updates/$NAME").writeText("바뀐 파일")
        assertEquals(InstallResult.Opened, updater.install(offer))
        assertContentEquals(installer, opened.last().readBytes())
    }

    @Test
    fun `운영체제와 프로세서에 맞는 설치 파일을 고른다`() {
        assertEquals("-macos-arm64.dmg", assetSuffix("Mac OS X", "aarch64"))
        assertEquals("-macos-x64.dmg", assetSuffix("Mac OS X", "x86_64"))
        assertEquals("-windows-x64.msi", assetSuffix("Windows 11", "amd64"))
        assertNull(assetSuffix("Linux", "amd64"))
        assertNull(assetSuffix("Windows 11", "aarch64"))
    }
}
