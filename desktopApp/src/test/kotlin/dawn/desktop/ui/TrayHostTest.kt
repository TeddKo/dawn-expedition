package dawn.desktop.ui

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class TrayHostTest {
    @Test
    fun `트레이 아이콘은 성공할 때까지 2초에서 30초까지 늘려 가며 다시 넣는다`() =
        runBlocking {
            val waits = mutableListOf<Long>()
            retryUntil({ waits.size == 6 }) { waits += it }
            assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), waits)
        }

    @Test
    fun `작업 표시줄 테마는 곧바로 읽고 그 뒤 5분마다 읽는다`() =
        runBlocking {
            val events = mutableListOf<String>()
            val stop = IllegalStateException()
            val result =
                runCatching {
                    followTaskbar({ true.also { events += "read" } }, { events += "dark $it" }) {
                        events += "wait $it"
                        if (events.size > 4) throw stop
                    }
                }
            assertEquals(stop.message, result.exceptionOrNull()?.message)
            val once = listOf("read", "dark true", "wait 300000")
            assertEquals(once + once, events)
        }

    @Test
    fun `라이브러리를 읽지 못한 기록에는 파일 이름과 오류 종류만 남긴다`() {
        val library = File("/Users/someone/app/libdawnpopup.dylib")
        val error = UnsatisfiedLinkError("${library.path}: no such file")
        assertEquals("libdawnpopup.dylib (UnsatisfiedLinkError)", loadFailure(library, error))
    }
}
