package dawn.desktop

import dawn.core.usage.RESET_SHIFT_MILLIS
import dawn.core.usage.SentAlert
import dawn.core.usage.leftPercent
import dawn.core.usage.newAlerts
import dawn.core.usage.stale
import dawn.desktop.settings.NumberSource
import dawn.desktop.text.text
import dawn.desktop.usage.ageText
import dawn.desktop.usage.limitName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/** 새 알림을 [notify]로 보낸 뒤의 보낸 알림 기록. 보내지 못한 것과 리셋이 5분 넘게 지난 것은 제외. */
fun deliverAlerts(
    state: AppState,
    now: Long,
    notify: (title: String, body: String) -> Boolean,
): Set<SentAlert> {
    val settings = state.settings
    val readings = state.usage?.limits.orEmpty()
    val delivered =
        newAlerts(readings, settings.alerts, settings.sentAlerts, settings.thresholds, now).filter { alert ->
            val left = leftPercent(readings.first { it.id == alert.id }, now)
            val body =
                settings.text.alert(alert.kind, left)
            val reading = readings.first { it.id == alert.id }
            val age = if (reading.stale(now)) " · ${ageText(reading, now, settings.text)}" else ""
            notify(limitName(alert.id.tool, alert.id.window, alert.id.model, settings), body + age)
        }
    return settings.sentAlerts.filterTo(HashSet()) { (it.resetsAt ?: Long.MAX_VALUE) > now - RESET_SHIFT_MILLIS } +
        delivered
}

/**
 * [limitMillis] 안에 답이 없으면 실패로 보는 [notify].
 *
 * 막힌 호출은 끊을 수 없어 따로 둔 데몬 스레드에 남기며, 뒤늦게 뜬 알림은 다음에 한 번 더 보낼 수 있음.
 */
private fun limited(
    limitMillis: Long,
    notify: (title: String, body: String) -> Boolean,
): (String, String) -> Boolean =
    { title, body ->
        val call = FutureTask { notify(title, body) }
        thread(isDaemon = true, name = "dawn-notify") { call.run() }
        try {
            call.get(limitMillis, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            false
        } catch (error: ExecutionException) {
            throw error.cause ?: error
        }
    }

/**
 * 화면 스레드 밖의 알림 보내기와 보낸 기록 저장.
 *
 * 보내는 중에 취소해도 기록까지 마치고, 겹친 호출은 앞의 기록 뒤에 실행해 같은 알림의 중복을 방지.
 */
internal suspend fun AppModel.sendAlerts(
    now: Long,
    notify: (title: String, body: String) -> Boolean,
    io: CoroutineDispatcher = Dispatchers.IO,
    limitMillis: Long = 30_000,
) = alertSending.withLock {
    withContext(NonCancellable + io) {
        val sent = deliverAlerts(state.value, now, limited(limitMillis, notify))
        if (sent != state.value.settings.sentAlerts) update { it.copy(sentAlerts = sent) }
    }
}

/** 화면 공유 중 숨기기를 켠 채 공유 중이면 상태바 숫자와 계정 이름을 가린 상태. */
fun AppState.hiddenWhileShared(shared: Boolean?): AppState =
    if (settings.hideWhileSharing && shared == true) {
        copy(settings = settings.copy(numberSource = NumberSource.Off, toolNames = emptyMap()))
    } else {
        this
    }
