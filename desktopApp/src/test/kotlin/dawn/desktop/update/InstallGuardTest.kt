package dawn.desktop.update

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SUFFIX = "-macos-arm64.dmg"
private const val NAME = "DawnExpedition-1.2.0$SUFFIX"

@OptIn(ExperimentalPathApi::class)
class InstallGuardTest {
    private val folder: Path = createTempDirectory()
    private val installer = ByteArray(1_000) { it.toByte() }
    private val requests = mutableListOf<String>()
    private val opened = mutableListOf<Path>()
    private val browsed = mutableListOf<URI>()
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                requests += exchange.requestURI.path
                val sum = MessageDigest.getInstance("SHA-256").digest(installer).joinToString("") { "%02x".format(it) }
                val body =
                    if (exchange.requestURI.path.endsWith(
                            NAME,
                        )
                    ) {
                        installer
                    } else {
                        "$sum  $NAME\n".encodeToByteArray()
                    }
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.write(body)
                exchange.close()
            }
            start()
        }
    private val downloads = "http://127.0.0.1:${server.address.port}/download/"
    private val offer = Offer("1.2.0", NAME, "${downloads}v1.2.0/$NAME", "${downloads}v1.2.0/SHA256SUMS.txt")
    private val updater =
        Updater(folder, "1.0.0", SUFFIX, "${downloads}latest", downloads, open = { opened.add(it) })
            .also { it.browse = { uri -> browsed.add(uri) } }

    @AfterTest
    fun cleanUp() {
        server.stop(0)
        folder.deleteRecursively()
    }

    @Test
    fun `연 설치 파일에는 내려받은 파일의 표시가 있다`() {
        assertEquals(InstallResult.Opened, updater.install(offer))

        val file = opened.single()
        if (System.getProperty("os.name").startsWith("Windows")) {
            assertTrue("ZoneId=3" in File("$file:Zone.Identifier").readText())
        } else {
            val process = ProcessBuilder("/usr/bin/xattr", "-p", "com.apple.quarantine", file.toString()).start()
            val value = process.inputStream.readAllBytes().decodeToString()
            assertTrue(value.startsWith("0083;"), value)
        }
    }

    @Test
    fun `표시를 못 하면 파일을 열지 않고 릴리스 페이지를 연다`() {
        updater.mark = { _, _ -> throw IOException("표시 실패") }

        assertEquals(InstallResult.Unmarked, updater.install(offer))
        assertEquals(emptyList(), opened)
        assertEquals(listOf(URI("https://github.com/TeddKo/dawn-expedition/releases")), browsed)
    }

    @Test
    fun `저장해 둔 값의 주소나 이름이 다르면 받지 않는다`() {
        val wrong =
            listOf(
                offer.copy(url = "http://example.invalid/$NAME"),
                offer.copy(url = "${downloads}v1.2.0/../../x/$NAME"),
                offer.copy(url = "${downloads}v1.2.0/other.dmg"),
                offer.copy(sumsUrl = "http://example.invalid/SHA256SUMS.txt"),
                offer.copy(file = "../$NAME"),
                offer.copy(file = "other.dmg"),
                offer.copy(version = "x"),
            )

        for (bad in wrong) assertEquals(InstallResult.Failed, updater.install(bad), bad.toString())
        assertEquals(emptyList(), requests)
        assertEquals(emptyList(), opened)
    }
}
