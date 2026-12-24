package dawn.desktop.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.awt.Desktop
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.outputStream
import kotlin.io.path.readText
import kotlin.io.path.writeText

private const val REPOSITORY = "TeddKo/dawn-expedition"
private const val RELEASES = "https://github.com/$REPOSITORY/releases"

/** 최신 릴리스를 묻는 주소와 내려받기를 허용하는 주소의 앞부분. */
internal data class UpdateSource(
    val latest: String,
    val downloads: String,
)

private val localServer = Regex("""http://(127\.0\.0\.1|localhost):\d{1,5}""")

/**
 * 빌드에 적힌 [flag]의 확인 주소. 표시가 없는 빌드는 어디에도 묻지 않음.
 *
 * 릴리스 워크플로만 `github`를 적고, 시험 서버는 이 컴퓨터의 주소만 받음.
 */
internal fun updateSource(flag: String?): UpdateSource? =
    when {
        flag == "github" -> {
            UpdateSource(
                "https://api.github.com/repos/$REPOSITORY/releases/latest",
                "https://github.com/$REPOSITORY/releases/download/",
            )
        }

        flag != null && localServer.matches(flag) -> {
            UpdateSource("$flag/latest", "$flag/download/")
        }

        else -> {
            null
        }
    }

/** 앱 이름만 담은 값. 버전이나 운영체제를 보내지 않음. */
private const val USER_AGENT = "DawnExpedition"

private const val DAY = 24 * 60 * 60_000L
private const val TIMEOUT = 30_000
private const val MAX_TEXT = 1 shl 20
private const val MAX_INSTALLER = 600L shl 20

private val json = Json { ignoreUnknownKeys = true }

/** 내려받아 여는 일의 결과. [Mismatch]는 SHA-256이 다른 파일. */
enum class InstallResult { Opened, Failed, Mismatch, Unmarked }

/** 새 버전 확인과 설치. 두 함수 모두 네트워크를 기다리므로 화면 스레드 밖에서 호출. */
interface Updates {
    /** 알고 있는 새 버전. 마지막으로 물은 지 하루가 지났으면 다시 물음. */
    fun check(now: Long): Offer?

    /** 설치 파일을 받아 SHA-256이 맞으면 엶. 사용자가 누른 때에만 호출. */
    fun install(offer: Offer): InstallResult
}

@Serializable
private data class Saved(
    val checkedAt: Long = 0,
    val offer: Offer? = null,
)

/**
 * GitHub 릴리스를 확인하는 [Updates].
 *
 * [folder]의 `update.json`에 물은 시각을 남겨 다시 켜도 하루에 한 번만 물음.
 */
class Updater(
    private val folder: Path,
    private val current: String,
    private val suffix: String,
    private val latest: String,
    private val downloads: String,
    private val open: (Path) -> Unit,
) : Updates {
    private val file = folder.resolve("update.json")

    /** 연 설치 파일에 내려받은 파일의 표시를 다는 일. 못 하면 [IOException]. */
    internal var mark: (Path, String) -> Unit = ::markDownloaded

    /** 릴리스 페이지를 여는 일. */
    internal var browse: (URI) -> Unit = { Desktop.getDesktop().browse(it) }

    override fun check(now: Long): Offer? {
        val saved = load()
        val known = saved.offer?.takeIf { newer(it.version, current) && it.url.startsWith(downloads) }
        // 저장해 둔 시각이 지금보다 뒤면 시계를 되돌린 것.
        if (now - saved.checkedAt in 0 until DAY) return known
        // 묻기 전에 남겨 실패해도 하루 안에 다시 묻지 않음. 남기지 못하면 묻지 않음.
        if (!save(Saved(now, known))) return known
        val found =
            try {
                val body = get(latest, "application/vnd.github+json") { it.readAtMost(MAX_TEXT) }
                offerOf(json.decodeFromString<Release>(body), current, suffix, downloads)
            } catch (_: IOException) {
                return known
            } catch (_: IllegalArgumentException) {
                return known
            }
        save(Saved(now, found))
        return found
    }

    override fun install(offer: Offer): InstallResult {
        // 저장해 둔 값이 바뀌었을 수 있어 쓰기 전에 다시 확인.
        if (!trusted(offer, suffix, downloads)) return InstallResult.Failed
        val updates = folder.resolve("updates")
        val part = updates.resolve("${offer.file}.part")
        return try {
            val expected = sha256Of(get(offer.sumsUrl) { it.readAtMost(MAX_TEXT) }, offer.file)
            if (expected == null) return InstallResult.Failed
            updates.createDirectories().listDirectoryEntries().forEach(Files::delete)
            val actual = get(offer.url) { download(it, part) }
            if (actual != expected) {
                Files.delete(part)
                return InstallResult.Mismatch
            }
            val installer = updates.resolve(offer.file)
            Files.move(part, installer, StandardCopyOption.ATOMIC_MOVE)
            try {
                mark(installer, offer.url)
            } catch (_: IOException) {
                // 표시가 없으면 운영체제가 검사를 건너뛰므로 열지 않고 브라우저로 받게 함.
                Files.delete(installer)
                browse(URI(RELEASES))
                return InstallResult.Unmarked
            }
            open(installer)
            InstallResult.Opened
        } catch (_: IOException) {
            InstallResult.Failed
        } catch (_: IllegalArgumentException) {
            // 주소의 모양이 잘못됨.
            InstallResult.Failed
        } catch (_: UnsupportedOperationException) {
            // 파일을 열 수 없는 환경.
            InstallResult.Failed
        } finally {
            if (part.exists()) part.toFile().delete()
        }
    }

    /** [to]에 쓰면서 계산한 SHA-256. */
    private fun download(
        from: InputStream,
        to: Path,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        to.outputStream().use { out ->
            val buffer = ByteArray(1 shl 16)
            var total = 0L
            while (true) {
                val count = from.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_INSTALLER) throw IOException("설치 파일이 너무 큼")
                digest.update(buffer, 0, count)
                out.write(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun <T> get(
        url: String,
        accept: String = "application/octet-stream",
        read: (InputStream) -> T,
    ): T {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT
        connection.readTimeout = TIMEOUT
        connection.useCaches = false
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept", accept)
        try {
            if (connection.responseCode !=
                HttpURLConnection.HTTP_OK
            ) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

    private fun InputStream.readAtMost(limit: Int): String {
        val bytes = readNBytes(limit + 1)
        if (bytes.size > limit) throw IOException("응답이 너무 큼")
        return bytes.decodeToString()
    }

    private fun load(): Saved =
        try {
            json.decodeFromString<Saved>(file.readText())
        } catch (_: IOException) {
            Saved()
        } catch (_: IllegalArgumentException) {
            Saved()
        }

    private fun save(saved: Saved): Boolean =
        try {
            folder.createDirectories()
            file.writeText(json.encodeToString(saved))
            true
        } catch (_: IOException) {
            false
        }
}
