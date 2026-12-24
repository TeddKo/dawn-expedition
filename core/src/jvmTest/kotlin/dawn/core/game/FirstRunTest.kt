package dawn.core.game

import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FirstRunTest {
    @Test
    fun `첫 실행에서 원정대장이 생기고 고른 알이 바로 부화한다`() {
        val egg = firstEggCandidates(1, Tool.Claude, content)
        val state = firstRun()
        val hero = state.hero(Tool.Claude)

        assertEquals(3, egg.distinct().size)
        assertEquals(egg.first(), hero.mainPet)
        assertNotNull(state.pets[hero.mainPet])
        assertEquals(1, hero.eggs)
        assertEquals(Tool.Claude, state.leader)
        assertEquals(hero.mainPet, leaderPet(state)?.species)
        assertEquals(listOf(firstTraitCandidates(1, content).first()), hero.traits.map { it.chosen })
        assertEquals(SAVE_VERSION, state.version)
    }

    @Test
    fun `후보에 없는 알이나 특성으로는 시작하지 않는다`() {
        val bad =
            FirstRun(Tool.Claude, 1, "새벽", Gender.Male, 0, "swordsman", "없는 특성", "nope", NOW, TODAY, emptyMap())

        assertEquals(GameState(), GameState().on(bad))
    }

    @Test
    fun `두 번째 첫 실행은 메인 환수를 바꾸지 못한다`() {
        val state = firstRun(seed = 1)
        val again =
            state.on(
                FirstRun(
                    Tool.Claude,
                    2,
                    "다시",
                    Gender.Male,
                    0,
                    "archer",
                    firstTraitCandidates(2, content).first(),
                    firstEggCandidates(2, Tool.Claude, content).first(),
                    NOW,
                    TODAY,
                    emptyMap(),
                ),
            )

        assertEquals(state, again)
    }

    @Test
    fun `사용 기록이 없는 도구의 캐릭터는 만들 수 없다`() {
        assertNull(firstRun().createHero(Tool.Codex).heroes[Tool.Codex])
    }

    @Test
    fun `캐릭터마다 다른 환수가 메인이 된다`() {
        repeat(200) { seed ->
            val state = twoHeroes(seed.toLong())

            assertEquals(
                2,
                state.heroes.values
                    .map { it.mainPet }
                    .distinct()
                    .size,
            )
        }
    }

    @Test
    fun `저장한 값을 다시 읽으면 같은 상태이고 앞선 버전은 읽지 않는다`() {
        val state = twoHeroes().settle(Tool.Claude to mapOf(TODAY to 50_000_000L))

        assertEquals(state, decodeSave(encodeSave(state)))
        assertNull(decodeSave(encodeSave(state.copy(version = SAVE_VERSION + 1))))
        assertNull(decodeSave("{"))
    }
}
