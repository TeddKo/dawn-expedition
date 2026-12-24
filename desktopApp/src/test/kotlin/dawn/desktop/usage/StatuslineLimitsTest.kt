package dawn.desktop.usage

import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class StatuslineLimitsTest {
    private val file = Files.createTempDirectory("limits").resolve("limits.json")

    @Test
    fun `초 단위 값을 밀리초 한도로 읽는다`() {
        Files.writeString(
            file,
            """{"at": 1700000000, "five_hour": {"used_percentage": 42.5, "resets_at": 1700001000},
            "seven_day": {"used_percentage": 7, "resets_at": 1700500000}}""",
        )

        assertEquals(
            listOf(
                reading(LimitWindow.Session, 42.5, 1_700_001_000_000),
                reading(LimitWindow.Weekly, 7.0, 1_700_500_000_000),
            ),
            readStatuslineLimits(file),
        )
    }

    @Test
    fun `없거나 깨진 값은 건너뛴다`() {
        assertEquals(emptyList(), readStatuslineLimits(file))
        for (text in listOf("", "{", "[]", """{"five_hour": {"used_percentage": 1, "resets_at": 2}}""")) {
            Files.writeString(file, text)
            assertEquals(emptyList(), readStatuslineLimits(file), text)
        }
        Files.writeString(
            file,
            """{"at": 1700000000, "five_hour": 3, "seven_day": {"used_percentage": 7, "resets_at": 1700500000}}""",
        )
        assertEquals(listOf(reading(LimitWindow.Weekly, 7.0, 1_700_500_000_000)), readStatuslineLimits(file))
    }

    private fun reading(
        window: LimitWindow,
        used: Double,
        resetsAt: Long,
    ) = LimitReading(LimitId(Tool.Claude, window), used, resetsAt, 1_700_000_000_000)
}
