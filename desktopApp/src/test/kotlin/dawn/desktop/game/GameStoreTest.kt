package dawn.desktop.game

import dawn.core.game.FirstRun
import dawn.core.game.Gender
import dawn.core.game.PinLeader
import dawn.core.game.firstEggCandidates
import dawn.core.game.firstTraitCandidates
import dawn.core.usage.Tool
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val DAY = 24 * 60 * 60_000L
private const val NOW = 20_000 * DAY

class GameStoreTest {
    private val folder: Path = Files.createTempDirectory("game")
    private val main = folder.resolve("game.json")
    private var now = NOW

    private fun store() = GameStore(folder, clock = { now }, newSeed = { 7L })

    private suspend fun GameStore.begin() =
        update {
            val content = assets.content
            send(
                FirstRun(
                    Tool.Claude,
                    state.seed,
                    "Ari",
                    Gender.Female,
                    0,
                    content.jobs.first(),
                    firstTraitCandidates(state.seed, content).first(),
                    firstEggCandidates(state.seed, Tool.Claude, content).first(),
                    now,
                    now / DAY,
                    emptyMap(),
                ),
            )
        }

    private fun files(prefix: String) = folder.listDirectoryEntries().map { it.name }.filter { it.startsWith(prefix) }

    @Test
    fun `처음에는 빈 원정대의 시드를 저장해 다시 켜도 같다`() =
        runBlocking {
            val first = assertNotNull(store().load())
            assertTrue(first.heroes.isEmpty())
            val again = assertNotNull(GameStore(folder, clock = { now }, newSeed = { 99L }).load())
            assertEquals(7L, again.seed)
        }

    @Test
    fun `명령으로 바꾼 상태를 저장하고 임시 파일은 남기지 않는다`() =
        runBlocking {
            store().begin()
            val loaded = assertNotNull(store().load())
            assertEquals("Ari", loaded.heroes.getValue(Tool.Claude).name)
            assertEquals(emptyList(), folder.listDirectoryEntries("*.tmp"))
        }

    @Test
    fun `바뀐 것이 없으면 다시 저장하지 않는다`() =
        runBlocking {
            val store = store()
            store.begin()
            Files.setLastModifiedTime(main, FileTime.fromMillis(0))
            store.update { send(PinLeader(null, now)) }
            assertEquals(0, Files.getLastModifiedTime(main).toMillis())
        }

    @Test
    fun `깨진 저장은 남겨 두고 직전 저장으로 복구한다`() =
        runBlocking {
            val store = store()
            store.begin()
            store.update { send(PinLeader(Tool.Claude, now)) }
            main.writeText("{ broken")
            val recovered = store()
            assertEquals(
                "Ari",
                recovered
                    .load()
                    ?.heroes
                    ?.get(Tool.Claude)
                    ?.name,
            )
            assertEquals(SaveTrouble.Recovered, recovered.trouble.value)
            val broken = files("game.broken")
            assertEquals(1, broken.size)
            assertEquals("{ broken", folder.resolve(broken.single()).readText())
        }

    @Test
    fun `백업까지 깨졌으면 새로 시작하고 깨진 파일은 남긴다`() =
        runBlocking {
            main.writeText("nothing")
            val store = store()
            assertTrue(assertNotNull(store.load()).heroes.isEmpty())
            assertEquals(SaveTrouble.Lost, store.trouble.value)
            assertEquals(1, files("game.broken").size)
        }

    @Test
    fun `더 새 버전의 저장은 덮어쓰지 않는다`() =
        runBlocking {
            main.writeText("""{"version":999}""")
            val store = store()
            assertNull(store.load())
            assertNull(store.update { })
            assertEquals(SaveTrouble.Newer, store.trouble.value)
            assertEquals("""{"version":999}""", main.readText())
            assertEquals(listOf("game.json"), files("game"))
        }

    @Test
    fun `하루 백업은 일곱 개까지만 남긴다`() =
        runBlocking {
            val store = store()
            store.begin()
            repeat(10) {
                now += DAY
                store.update { send(PinLeader(if (it % 2 == 0) Tool.Claude else null, now)) }
            }
            assertEquals(7, files("game.day-").size)
            assertTrue(folder.resolve("game.previous.json").exists())
        }

    @Test
    fun `콘텐츠는 한 번만 읽는다`() =
        runBlocking {
            val store = store()
            assertSame(store.assets(), store.assets())
        }
}
