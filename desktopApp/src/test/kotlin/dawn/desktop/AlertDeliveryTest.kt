package dawn.desktop

import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.AlertKind
import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.SentAlert
import dawn.core.usage.Tool
import dawn.desktop.settings.AppSettings
import dawn.desktop.settings.NumberSource
import dawn.desktop.settings.SettingsStore
import dawn.desktop.usage.UsageSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 1_000_000_000L

class AlertDeliveryTest {
    private val id = LimitId(Tool.Claude, LimitWindow.Session)
    private val reading = LimitReading(id, 80.0, NOW + 60_000, NOW)

    private fun state(settings: AppSettings) =
        AppState(
            settings,
            UsageSnapshot(listOf(reading), emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet()),
            hero = ActorStatus(null, halo = false),
            pet = ActorStatus(null, halo = false),
            activity = ActivityState(Activity.Resting, 0),
        )

    private val warning = AppSettings(alerts = setOf(AlertKind.Warning), toolNames = mapOf(Tool.Claude to "회사"))

    @Test
    fun `알림은 보낸 뒤에만 보낸 것으로 남긴다`() {
        val system = FakeSystemServices(succeeds = false)
        assertEquals(warning.sentAlerts, deliverAlerts(state(warning), NOW, system::notify))
        system.succeeds = true
        val sent = deliverAlerts(state(warning), NOW, system::notify)
        assertEquals(setOf(SentAlert(id, AlertKind.Warning, NOW + 60_000)), sent)
        assertEquals("notify 회사 5시간 / 남음 20%", system.calls.last())
        system.calls.clear()
        deliverAlerts(state(warning.copy(sentAlerts = sent)), NOW, system::notify)
        assertEquals(emptyList(), system.calls)
    }

    @Test
    fun `알림은 화면 스레드 밖에서 보내고 겹쳐 불러도 한 번만 보낸다`() {
        val folder = Files.createTempDirectory("dawn-alerts")
        val store = SettingsStore(folder.resolve("settings.json"))
        store.save(warning)
        val snapshot = state(warning).usage ?: error("usage")
        val model = AppModel(store, collect = { snapshot }, statusline = { emptyList() }, clock = { NOW })
        val caller = Thread.currentThread()
        val threads = mutableListOf<Thread>()
        val slow = { _: String, _: String ->
            synchronized(threads) { threads += Thread.currentThread() }
            Thread.sleep(200)
            true
        }
        runBlocking {
            model.refresh()
            val first = launch { model.sendAlerts(NOW, slow) }
            val second = launch { model.sendAlerts(NOW, slow) }
            delay(50)
            first.cancel()
            joinAll(first, second)
        }
        assertEquals(1, threads.size)
        assertTrue(caller !in threads)
        assertEquals(setOf(SentAlert(id, AlertKind.Warning, NOW + 60_000)), model.state.value.settings.sentAlerts)
        folder.toFile().deleteRecursively()
    }

    @Test
    fun `답이 없는 알림은 제한 시간 뒤에 포기해 다음 알림과 종료를 막지 않는다`() {
        val folder = Files.createTempDirectory("dawn-alerts")
        val store = SettingsStore(folder.resolve("settings.json"))
        store.save(warning)
        val snapshot = state(warning).usage ?: error("usage")
        val model = AppModel(store, collect = { snapshot }, statusline = { emptyList() }, clock = { NOW })
        val never = CountDownLatch(1)
        val hanging = { _: String, _: String ->
            never.await()
            true
        }
        runBlocking {
            model.refresh()
            withTimeout(5_000) { model.sendAlerts(NOW, hanging, limitMillis = 100) }
            assertEquals(emptySet(), model.state.value.settings.sentAlerts)
            withTimeout(5_000) { model.sendAlerts(NOW, { _, _ -> true }, limitMillis = 100) }
        }
        assertEquals(setOf(SentAlert(id, AlertKind.Warning, NOW + 60_000)), model.state.value.settings.sentAlerts)
        never.countDown()
        folder.toFile().deleteRecursively()
    }

    @Test
    fun `리셋이 지난 창의 기록은 5분 뒤에 지운다`() {
        val old = SentAlert(id, AlertKind.Critical, NOW)
        val state = state(AppSettings(sentAlerts = setOf(old)))
        assertEquals(setOf(old), deliverAlerts(state, NOW + 5 * 60_000 - 1) { _, _ -> true })
        assertEquals(emptySet(), deliverAlerts(state, NOW + 5 * 60_000) { _, _ -> true })
    }

    @Test
    fun `화면 공유 중 숨기기를 켜면 상태바 숫자와 계정 이름을 가린다`() {
        val hiding = warning.copy(hideWhileSharing = true)
        val hidden = state(hiding).hiddenWhileShared(true).settings
        assertEquals(NumberSource.Off to emptyMap<Tool, String>(), hidden.numberSource to hidden.toolNames)
        assertEquals(hiding, state(hiding).hiddenWhileShared(false).settings)
        assertEquals(hiding, state(hiding).hiddenWhileShared(null).settings)
        assertEquals(warning, state(warning).hiddenWhileShared(true).settings)
    }
}
