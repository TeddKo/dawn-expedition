package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SaveRepairTest {
    private val state = firstRun()

    private fun broken(
        old: String,
        new: String,
    ) = assertNotNull(decodeSave(encodeSave(state).replace(old, new)))

    @Test
    fun `모르는 도구는 버리고 나머지를 읽는다`() {
        assertEquals(state, broken("\"modes\":{}", "\"modes\":{\"Future\":\"Rest\"}"))
        assertEquals(state, broken("\"zones\":{}", "\"zones\":{\"Future\":1}"))
        assertEquals(null, broken("\"leader\":\"Claude\"", "\"leader\":\"Future\"").leader)
        val bundle = "\"bundles\":[{\"tool\":\"Future\",\"window\":\"Session\",\"resetsAt\":1}]"
        assertEquals(state, broken("\"bundles\":[]", bundle))
    }

    @Test
    fun `앞선 버전과 깨진 저장을 구별한다`() {
        val newer = encodeSave(state.copy(version = SAVE_VERSION + 1))

        assertEquals(SaveRead.Newer, readSave(newer.replace("\"stage\":1,", "\"stage\":\"new\",")))
        assertEquals(SaveRead.Corrupt, readSave("{"))
        assertEquals(SaveRead.Corrupt, readSave("[]"))
        assertEquals(SaveRead.Loaded(state), readSave(encodeSave(state)))
    }

    @Test
    fun `유한하지 않은 값이 든 상태도 저장하고 고쳐 읽는다`() {
        val odd = state.copy(gold = Double.POSITIVE_INFINITY, books = Double.NaN)

        assertEquals(state.copy(gold = 0.0, books = 0.0), decodeSave(encodeSave(odd)))
    }

    @Test
    fun `어긋난 목록과 스테이지, 무한한 수는 고쳐 읽는다`() {
        assertEquals(listOf(null, null), broken("\"companions\":[null,null]", "\"companions\":[]").companions)
        assertEquals(content.economy.stages.total, broken("\"stage\":1,", "\"stage\":2000000000,").stage)
        assertEquals(1, broken("\"stage\":1,", "\"stage\":-7,").stage)
        assertEquals(0.0, broken("\"gold\":0.0", "\"gold\":1e999").gold)
        assertEquals(0L, broken("\"huntUnits\":0", "\"huntUnits\":9223372036854775807").huntUnits)
    }
}
