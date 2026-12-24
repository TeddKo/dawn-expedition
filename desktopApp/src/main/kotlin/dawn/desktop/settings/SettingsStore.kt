package dawn.desktop.settings

import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

private val json = Json { ignoreUnknownKeys = true }

/** 설정과 기록 캐시를 두는 앱 폴더. */
fun appDir(
    windows: Boolean,
    environment: Map<String, String>,
    home: Path,
): Path {
    val parent =
        if (windows) {
            environment["APPDATA"]?.let { Path.of(it) } ?: home.resolve("AppData/Roaming")
        } else {
            home.resolve("Library/Application Support")
        }
    return parent.resolve("DawnExpedition")
}

/** 설정 파일 읽기와 쓰기. */
class SettingsStore(
    private val file: Path,
    private val read: (Path) -> String = { it.readText() },
) {
    private var unreadable = false

    /**
     * 저장한 설정. 깨진 파일은 `settings.broken.json`으로 옮기고 기본값을 사용.
     *
     * 읽지 못하면 기본값을 쓰고 이 저장소는 더 저장하지 않음.
     */
    fun load(): AppSettings {
        if (!file.exists()) return AppSettings()
        return try {
            json.decodeFromString<AppSettings>(read(file))
        } catch (_: IOException) {
            unreadable = true
            AppSettings()
        } catch (_: IllegalArgumentException) {
            backUp()
            AppSettings()
        }
    }

    /** 임시 파일에 쓰고 이름을 바꾸는 저장. 실패하면 이전 파일을 유지. */
    fun save(settings: AppSettings) {
        if (unreadable) return
        var temporary: Path? = null
        try {
            val folder = file.toAbsolutePath().parent.createDirectories()
            val written = Files.createTempFile(folder, "settings", ".tmp").also { temporary = it }
            written.writeText(json.encodeToString(settings))
            Files.move(written, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            return
        } finally {
            temporary?.let(Files::deleteIfExists)
        }
    }

    private fun backUp() {
        try {
            Files.move(file, file.resolveSibling("settings.broken.json"), StandardCopyOption.REPLACE_EXISTING)
        } catch (_: IOException) {
            return
        }
    }
}
