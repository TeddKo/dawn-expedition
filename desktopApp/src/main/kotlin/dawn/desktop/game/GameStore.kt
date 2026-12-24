package dawn.desktop.game

import dawn.core.expedition.Usage
import dawn.core.expedition.advance
import dawn.core.expedition.challengeBoss
import dawn.core.expedition.rematchBoss
import dawn.core.game.GameCommand
import dawn.core.game.GameState
import dawn.core.game.SaveRead
import dawn.core.game.encodeSave
import dawn.core.game.readSave
import dawn.core.game.reduce
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.SecureRandom
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText

private const val DAY_MILLIS = 24 * 60 * 60_000L
private const val DAILY_BACKUPS = 7

/** 저장 파일에서 생긴 문제. */
enum class SaveTrouble {
    /** 더 새 버전의 앱이 쓴 저장. 읽지도 쓰지도 않음. */
    Newer,

    /** 저장 파일을 지금 읽을 수 없음. 덮어쓰지 않음. */
    Unreadable,

    /** 깨진 저장을 남겨 두고 백업으로 되돌림. */
    Recovered,

    /** 깨진 저장을 남겨 두고 새로 시작. */
    Lost,
}

/** 상태를 [reduce]로만 바꾸는 한 번의 작업. */
class GameScope(
    val assets: GameAssets,
    start: GameState,
) {
    var state: GameState = start
        private set

    fun send(command: GameCommand) {
        state = reduce(state, command, assets.content)
    }

    /** [now]까지의 원정. */
    fun play(
        usage: Usage,
        now: Long,
    ) {
        state = advance(state, usage, now, assets.expedition)
    }

    /** 직접 도전. [boss]가 null이면 앞을 막은 지역 보스, 아니면 이긴 보스와 다시. [play]한 뒤에 부름. */
    fun challenge(
        boss: String?,
        usage: Usage,
        now: Long,
    ) {
        state =
            if (boss == null) {
                challengeBoss(state, usage, now, assets.expedition)
            } else {
                rematchBoss(state, usage, boss, now, assets.expedition)
            }
    }
}

/**
 * [GameState] 하나의 주인. [folder]의 `game.json`에 저장.
 *
 * 작업은 [dispatcher]에서 하나씩 실행. 같은 폴더를 두 프로세스가 열지 않도록 [dawn.desktop.lockInstance] 뒤에만 생성.
 */
class GameStore(
    private val folder: Path,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newSeed: () -> Long = { SecureRandom().nextLong() },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) {
    private val file = folder.resolve("game.json")
    private val previous = folder.resolve("game.previous.json")
    private val mutableState = MutableStateFlow<GameState?>(null)
    private val mutableTrouble = MutableStateFlow<SaveTrouble?>(null)
    private val parsed = lazy { loadGameAssets() }
    private var loaded = false

    /** 게임 입력의 기억. [update] 안에서만 씀. */
    val memory: FeedMemory by lazy { FeedMemory(folder.resolve("feed.json")) }
    private var written: GameState? = null

    /** 지금 상태. 읽기 전이나 저장을 건드리면 안 되는 때는 null. */
    val state: StateFlow<GameState?> = mutableState.asStateFlow()

    /** 저장 파일에서 생긴 문제. */
    val trouble: StateFlow<SaveTrouble?> = mutableTrouble.asStateFlow()

    /** 한 번만 읽는 콘텐츠. */
    suspend fun assets(): GameAssets = withContext(dispatcher) { parsed.value }

    /** 처음이면 저장 파일을 읽은 지금 상태. */
    suspend fun load(): GameState? = withContext(dispatcher) { loadOnce() }

    /** [block]이 보낸 명령을 적용하고, 상태가 달라졌으면 저장. 쓸 수 없는 저장이면 실행하지 않고 null. */
    suspend fun update(block: GameScope.() -> Unit): GameState? =
        withContext(dispatcher) {
            val current = loadOnce() ?: return@withContext null
            val next = GameScope(parsed.value, current).apply(block).state
            mutableState.value = next
            save(next)
            next
        }

    /** 명령 하나. */
    suspend fun send(command: GameCommand): GameState? = update { send(command) }

    private fun loadOnce(): GameState? {
        if (loaded) return mutableState.value
        val backups = backups()
        val read = if (file.exists()) read(file) else null
        if (read == null && file.exists()) return fail(SaveTrouble.Unreadable)
        if (read == SaveRead.Newer) return fail(SaveTrouble.Newer)
        // 앞서 읽지 못했어도 지금 읽었으면 경고를 거둠.
        mutableTrouble.value = null
        var state = (read as? SaveRead.Loaded)?.state
        written = state
        if (state == null && (read == SaveRead.Corrupt || backups.isNotEmpty())) {
            if (read == SaveRead.Corrupt && !setAside()) return fail(SaveTrouble.Unreadable)
            state = backups.firstNotNullOfOrNull { (read(it) as? SaveRead.Loaded)?.state }
            mutableTrouble.value = if (state == null) SaveTrouble.Lost else SaveTrouble.Recovered
        }
        loaded = true
        val result = state ?: GameState(seed = newSeed())
        mutableState.value = result
        save(result)
        return result
    }

    private fun fail(trouble: SaveTrouble): GameState? {
        mutableTrouble.value = trouble
        loaded = trouble == SaveTrouble.Newer
        return null
    }

    private fun read(path: Path): SaveRead? =
        try {
            readSave(path.readText())
        } catch (_: java.nio.charset.CharacterCodingException) {
            SaveRead.Corrupt
        } catch (_: IOException) {
            null
        }

    private fun setAside(): Boolean =
        try {
            Files.move(file, folder.resolve("game.broken-${clock()}.json"))
            true
        } catch (_: IOException) {
            false
        }

    /** 직전 저장, 그다음 새 날짜 순서의 하루 백업. */
    private fun backups(): List<Path> =
        if (!folder.exists()) {
            emptyList()
        } else {
            listOfNotNull(previous.takeIf { it.exists() }) + daily()
        }

    private fun daily(): List<Path> =
        folder
            .listDirectoryEntries("game.day-*.json")
            .sortedByDescending {
                it.name
                    .removePrefix("game.day-")
                    .removeSuffix(".json")
                    .toLongOrNull()
            }

    /** 임시 파일에 다 쓴 뒤 바꿔치기. 실패하면 이전 파일을 두고 다음 변경 때 다시 저장. */
    private fun save(state: GameState) {
        if (state == written) return
        var temporary: Path? = null
        try {
            folder.createDirectories()
            val next = Files.createTempFile(folder, "game", ".tmp").also { temporary = it }
            FileChannel.open(next, StandardOpenOption.WRITE).use { channel ->
                val bytes = ByteBuffer.wrap(encodeSave(state).encodeToByteArray())
                while (bytes.hasRemaining()) channel.write(bytes)
                channel.force(true)
            }
            keepBackups()
            Files.move(next, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            written = state
        } catch (_: IOException) {
            return
        } finally {
            temporary?.let(Files::deleteIfExists)
        }
    }

    private fun keepBackups() {
        // 깨진 파일은 읽을 때 옮겼으므로 여기의 원본은 읽혔거나 이 앱이 쓴 것.
        if (!file.exists()) return
        Files.copy(file, previous, StandardCopyOption.REPLACE_EXISTING)
        val today = folder.resolve("game.day-${clock().floorDiv(DAY_MILLIS)}.json")
        if (!today.exists()) Files.copy(file, today)
        daily().drop(DAILY_BACKUPS).forEach(Files::deleteIfExists)
    }
}
