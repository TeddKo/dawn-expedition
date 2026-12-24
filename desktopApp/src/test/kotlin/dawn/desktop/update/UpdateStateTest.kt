package dawn.desktop.update

import dawn.desktop.AppModel
import dawn.desktop.settings.SettingsStore
import dawn.desktop.usage.UsageSnapshot
import kotlinx.coroutines.runBlocking
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalPathApi::class)
class UpdateStateTest {
    private class FakeUpdates(
        var result: InstallResult = InstallResult.Opened,
    ) : Updates {
        var checks = 0
        var installs = 0

        override fun check(now: Long): Offer {
            checks++
            return Offer("1.2.0", "a.dmg", "u", "s")
        }

        override fun install(offer: Offer): InstallResult {
            installs++
            return result
        }
    }

    private val folder: Path = createTempDirectory()
    private val updates = FakeUpdates()

    @AfterTest
    fun cleanUp() {
        folder.deleteRecursively()
    }

    private fun model() =
        AppModel(
            SettingsStore(folder.resolve("settings.json")),
            collect = { UsageSnapshot(emptyList(), emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet()) },
            statusline = { emptyList() },
            clock = { 0 },
            updates = updates,
        )

    @Test
    fun `끄면 묻지 않고 알림도 숨긴다`() =
        runBlocking {
            val model = model()
            model.checkUpdate()
            assertEquals(UpdateState("1.2.0"), model.state.value.update)
            model.update { it.copy(checkUpdates = false) }
            assertNull(model.state.value.update)
            model.checkUpdate()
            assertEquals(1, updates.checks)
            model.installUpdate { error("끈 뒤에는 설치하지 않음") }
            assertEquals(0, updates.installs)
        }

    @Test
    fun `확인만으로는 설치하지 않고 누르면 연 뒤에 끝낸다`() =
        runBlocking {
            val model = model()
            var quits = 0
            model.checkUpdate()
            model.refresh()
            assertEquals(0, updates.installs)
            model.installUpdate { quits++ }
            assertEquals(1 to 1, updates.installs to quits)
        }

    @Test
    fun `설치하지 못하면 이유를 남기고 끝내지 않는다`() =
        runBlocking {
            val model = model()
            updates.result = InstallResult.Mismatch
            model.checkUpdate()
            model.installUpdate { error("끝내면 안 됨") }
            assertEquals(UpdateState("1.2.0", InstallPhase.Mismatch), model.state.value.update)
        }
}
