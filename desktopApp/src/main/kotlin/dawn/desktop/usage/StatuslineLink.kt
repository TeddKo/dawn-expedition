package dawn.desktop.usage

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Claude 상태줄의 연결 상태. [Broken]은 명령은 연결돼 있지만 저장 스크립트가 없는 상태. */
enum class LinkStatus { Connected, Broken, NotConnected, Unreadable }

/**
 * 연결 해제의 결과.
 *
 * [Edited]는 연결 뒤에 명령이 바뀐 것, [NoRestoreData]는 원래 상태줄 기록이 없는 것.
 */
enum class UnlinkResult { Done, Edited, Unreadable, NoRestoreData, WriteFailed }

/**
 * Claude Code 설정의 상태줄에 한도 저장 스크립트를 끼우고 빼는 연결.
 *
 * 기존 명령은 설정 파일 옆의 파일에 옮겨 적어 따옴표를 다시 감싸지 않고 실행.
 * 원래 상태줄의 기록도 설정 파일 옆에 두어 [appDir]이 지워져도 복구 가능.
 * [gitBash]는 Windows에서 Claude Code가 상태줄을 실행하는 Git Bash 경로, 없으면 PowerShell.
 */
class StatuslineLink(
    private val settingsFile: Path,
    appDir: Path,
    private val windows: Boolean,
    private val gitBash: String? = if (windows) findGitBash() else null,
    private val beforeReplace: () -> Unit = {},
) {
    private val appDir = appDir.toAbsolutePath()
    private val bridge = this.appDir.resolve(if (windows) "statusline_bridge.ps1" else "statusline_bridge.sh")
    private val beside = settingsFile.toAbsolutePath()
    private val stateFile = beside.resolveSibling("dawn-statusline.json")

    /** 연결 스크립트가 한도를 저장하는 파일. */
    val limitsFile: Path = this.appDir.resolve("claude-limits.json")

    /** 설정 파일의 지금 연결 상태. */
    fun status(): LinkStatus {
        val settings = read() ?: return LinkStatus.Unreadable
        val command = command(settings["statusLine"])
        return when {
            command == null || !ours(command) -> LinkStatus.NotConnected
            Files.isRegularFile(bridge) -> LinkStatus.Connected
            else -> LinkStatus.Broken
        }
    }

    /** 상태줄 연결. 이미 연결됐거나 깨졌으면 스크립트만 새로 쓰고, 읽을 수 없는 설정은 그대로 둠. */
    fun connect() {
        val status = status()
        if (status == LinkStatus.Unreadable) return
        Files.createDirectories(appDir)
        copyBridge()
        if (status != LinkStatus.NotConnected) return

        rewrite(::linked)
    }

    private fun linked(settings: JsonObject): JsonObject {
        val original = settings["statusLine"] as? JsonObject
        Files.createDirectories(beside.parent)
        val command = bridgeCommand(command(original))
        record(command, original)
        val statusLine =
            original.orEmpty() + mapOf("type" to JsonPrimitive("command"), "command" to JsonPrimitive(command))
        return JsonObject(settings + ("statusLine" to JsonObject(statusLine)))
    }

    /**
     * 앞 버전이 앱 폴더에 남긴 Claude 설정 전체의 사본을 지움. 키가 담겨 있을 수 있음.
     *
     * 연결돼 있는데 원래 상태줄의 기록이 없으면 사본에서 상태줄만 옮긴 뒤에 지움.
     * 설정이나 사본을 읽지 못하면 그대로 둠.
     */
    fun dropOldCopy() {
        val copy = appDir.resolve(OLD_COPY)
        if (Files.notExists(copy)) return
        val kept = parse(copy) ?: return
        val settings = read() ?: return
        val command = command(settings["statusLine"])
        try {
            if (command != null && ours(command) && parse(stateFile) == null) {
                record(command, kept["statusLine"] as? JsonObject)
            }
            Files.delete(copy)
        } catch (_: IOException) {
            // 다음에 켤 때 다시 함.
        }
    }

    /** 연결한 [command]와 원래 상태줄 [original]의 기록. */
    private fun record(
        command: String,
        original: JsonObject?,
    ) {
        val state =
            buildMap {
                put("command", JsonPrimitive(command))
                original?.let { put("original", it) }
            }
        Files.writeString(stateFile, JsonObject(state).toString())
    }

    /** 원래 상태줄로 복구. 연결 뒤에 사용자가 바꾼 명령은 그대로 두고 그 이유를 반환. */
    fun disconnect(): UnlinkResult {
        var result = UnlinkResult.Unreadable
        try {
            rewrite { settings ->
                val current = settings["statusLine"] as? JsonObject
                val command = command(current)
                val state = parse(stateFile)
                result =
                    when {
                        command == null || !ours(command) -> UnlinkResult.Done
                        state == null -> UnlinkResult.NoRestoreData
                        command != command(state) -> UnlinkResult.Edited
                        else -> UnlinkResult.Done
                    }
                if (current != null && state != null && command == command(state)) {
                    restored(settings, current, state)
                } else {
                    null
                }
            }
        } catch (_: IOException) {
            return UnlinkResult.WriteFailed
        }
        return result
    }

    private fun restored(
        settings: JsonObject,
        current: JsonObject,
        state: JsonObject,
    ): JsonObject {
        val original = state["original"] as? JsonObject ?: return JsonObject(settings - "statusLine")
        val restored = current.toMutableMap()
        for (key in listOf("type", "command")) {
            original[key]?.let { restored[key] = it } ?: restored.remove(key)
        }
        return JsonObject(settings + ("statusLine" to JsonObject(restored)))
    }

    /**
     * 설정을 [change]한 값으로 교체. 읽을 수 없는 설정이나 null인 결과는 그대로 둠.
     *
     * 바꾸기 직전에 파일이 달라졌으면 다시 읽고, 계속 달라지면 [IOException].
     */
    private fun rewrite(change: (JsonObject) -> JsonObject?) {
        repeat(ATTEMPTS) {
            val before = content()
            val settings = read() ?: return
            val next = change(settings) ?: return
            if (save(next, before)) return
        }
        throw IOException("설정 파일이 계속 바뀜")
    }

    private fun content(): String? = if (Files.exists(settingsFile)) Files.readString(settingsFile) else null

    private fun read(): JsonObject? {
        if (Files.notExists(settingsFile, LinkOption.NOFOLLOW_LINKS)) return JsonObject(emptyMap())
        val settings = parse(settingsFile) ?: return null
        return settings.takeIf { it["statusLine"] == null || it["statusLine"] is JsonObject }
    }

    private fun parse(file: Path): JsonObject? =
        try {
            Json.parseToJsonElement(Files.readString(file).removePrefix(BOM)) as? JsonObject
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun command(statusLine: Any?): String? =
        ((statusLine as? JsonObject)?.get("command") as? JsonPrimitive)?.contentOrNull

    private fun ours(command: String) = quote(slashed(bridge)) in command

    private fun quote(word: String) = if (windows) windowsQuote(word) else shellQuote(word)

    private fun copyBridge() {
        val stream = checkNotNull(javaClass.getResourceAsStream("/${bridge.fileName}"))
        stream.use { Files.copy(it, bridge, StandardCopyOption.REPLACE_EXISTING) }
    }

    private fun bridgeCommand(original: String?): String {
        val run = original?.takeIf { it.isNotBlank() }?.let(::originalRunner).orEmpty()
        val arguments = (listOf(slashed(bridge), slashed(limitsFile)) + run).map(::quote)
        if (windows) {
            val script = listOf("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File")
            return (script + arguments).joinToString(" ")
        }
        val bridged = "sh " + arguments.joinToString(" ")
        val fallback = if (run.isEmpty()) "" else " else " + run.joinToString(" ", transform = ::quote) + ";"
        return "if [ -f ${quote(slashed(bridge))} ]; then $bridged;$fallback fi"
    }

    private fun originalRunner(original: String): List<String> {
        val bash = gitBash
        if (windows && bash == null) {
            val script = beside.resolveSibling("dawn-statusline-original.ps1")
            Files.writeString(script, "$BOM$original\nexit ${'$'}LASTEXITCODE\n")
            return listOf("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", slashed(script))
        }
        val script = beside.resolveSibling("dawn-statusline-original.sh")
        Files.writeString(script, "$original\n")
        return listOf(bash?.replace('\\', '/') ?: "sh", slashed(script))
    }

    private fun save(
        settings: JsonObject,
        before: String?,
    ): Boolean {
        val exists = before != null
        val target = if (exists) settingsFile.toRealPath() else settingsFile.toAbsolutePath()
        Files.createDirectories(target.parent)
        val temp = Files.createTempFile(target.parent, "settings", ".tmp")
        try {
            if (exists && "posix" in target.fileSystem.supportedFileAttributeViews()) {
                Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(target))
            }
            Files.writeString(temp, pretty.encodeToString(JsonObject.serializer(), settings) + "\n")
            beforeReplace()
            if (content() != before) return false
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            return true
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private companion object {
        const val ATTEMPTS = 3
        const val OLD_COPY = "settings.backup.json"
        val BOM = Char(0xFEFF).toString()

        @OptIn(ExperimentalSerializationApi::class)
        val pretty =
            Json {
                prettyPrint = true
                prettyPrintIndent = "  "
            }
    }
}

private fun slashed(path: Path) = path.toString().replace('\\', '/')

private fun shellQuote(word: String) = "'" + word.replace("'", "'\\''") + "'"

/** 경로만 큰따옴표로 감싸 Git Bash와 PowerShell 모두에서 같은 값으로 전달. */
private fun windowsQuote(word: String) = if ('/' !in word) word else "\"$word\""

private fun findGitBash(): String? =
    listOfNotNull(
        System.getenv("CLAUDE_CODE_GIT_BASH_PATH"),
        System.getenv("ProgramFiles")?.plus("\\Git\\bin\\bash.exe"),
        System.getenv("LOCALAPPDATA")?.plus("\\Programs\\Git\\bin\\bash.exe"),
    ).firstOrNull { Files.isRegularFile(Path.of(it)) }
