package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

private fun GameState.use(
    minute: Long,
    claude: Long = 0,
    codex: Long = 0,
    retired: Set<Tool> = emptySet(),
) = on(Activity(NOW + HOUR + minute * MINUTE, mapOf(Tool.Claude to claude, Tool.Codex to codex), retired))

private val both = mapOf(Tool.Claude to 1L, Tool.Codex to 1L)

class PartyRulesTest {
    @Test
    fun `지금 쓰는 도구의 캐릭터가 모두 출전하고 대원은 50퍼센트다`() {
        val state = twoHeroes().use(20, claude = 5, codex = 3)

        assertEquals(
            listOf(Fighter(Tool.Claude, true, 100), Fighter(Tool.Codex, false, 50)),
            fighters(state, both, emptySet()),
        )
        assertEquals(listOf(Fighter(Tool.Codex, true, 100)), fighters(state, mapOf(Tool.Codex to 1L), emptySet()))
        assertEquals(listOf(Fighter(Tool.Claude, true, 100)), fighters(state, emptyMap(), emptySet()))
        assertEquals(listOf(Fighter(Tool.Claude, true, 100)), fighters(state, both, setOf(Tool.Codex)))
        assertEquals(emptyList(), fighters(state, both, setOf(Tool.Claude, Tool.Codex)))
    }

    @Test
    fun `늘 출전과 쉬게 하기는 사용량보다 앞서고 리타이어는 늘 쉰다`() {
        val state =
            twoHeroes()
                .on(SetFightMode(Tool.Codex, FightMode.Always))
                .on(SetFightMode(Tool.Claude, FightMode.Rest))

        assertEquals(listOf(Fighter(Tool.Codex, true, 100)), fighters(state, mapOf(Tool.Claude to 9L), emptySet()))
        assertEquals(emptyList(), fighters(state, emptyMap(), setOf(Tool.Codex)))
    }

    @Test
    fun `원정대장은 최근 토큰이 가장 많은 도구이고 적어도 10분 유지한다`() {
        val codex = twoHeroes().use(20, claude = 1, codex = 9)

        assertEquals(Tool.Codex, codex.leader)
        assertEquals(Tool.Codex, codex.use(29, claude = 9, codex = 1).leader)
        assertEquals(Tool.Claude, codex.use(30, claude = 9, codex = 1).leader)
        assertEquals(Tool.Codex, codex.use(90).leader)
        assertEquals(Tool.Claude, codex.use(21, claude = 1, codex = 9, retired = setOf(Tool.Codex)).leader)
    }

    @Test
    fun `고정한 도구가 원정대장이고 리타이어하면 대신 선다`() {
        val pinned = twoHeroes().on(PinLeader(Tool.Codex, NOW + HOUR))

        assertEquals(Tool.Codex, pinned.use(60, claude = 9).leader)
        assertEquals(Tool.Claude, pinned.use(61, retired = setOf(Tool.Codex)).leader)
        assertEquals(Tool.Codex, pinned.use(61, retired = setOf(Tool.Codex)).use(62).leader)
    }

    @Test
    fun `원정대장을 바꾸면 원정대장과 메인 환수만 바뀌고 잃는 것이 없다`() {
        val state = twoHeroes().settle(Tool.Claude to mapOf(TODAY to 9_000_000L))
        val changed = state.on(PinLeader(Tool.Codex, NOW + 2 * HOUR))

        assertEquals(state.hero(Tool.Codex).mainPet, leaderPet(changed)?.species)
        assertEquals(state, changed.copy(leader = state.leader, leaderSince = state.leaderSince, pinned = state.pinned))
    }

    @Test
    fun `고정한 원정대장은 도구를 안 써도 리타이어만 아니면 100퍼센트로 싸운다`() {
        val pinned =
            twoHeroes()
                .on(SetFightMode(Tool.Codex, FightMode.Rest))
                .on(PinLeader(Tool.Codex, NOW + HOUR))

        assertEquals(
            listOf(Fighter(Tool.Codex, true, 100), Fighter(Tool.Claude, false, 50)),
            fighters(pinned, mapOf(Tool.Claude to 9L), emptySet()),
        )
        assertEquals(listOf(Fighter(Tool.Codex, true, 100)), fighters(pinned, emptyMap(), emptySet()))
        assertEquals(Tool.Codex, pinned.use(60, claude = 9).leader)
        assertEquals(listOf(Fighter(Tool.Claude, true, 100)), fighters(pinned, emptyMap(), setOf(Tool.Codex)))
    }
}
