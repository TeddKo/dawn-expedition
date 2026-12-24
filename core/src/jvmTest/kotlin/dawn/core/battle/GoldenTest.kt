package dawn.core.battle

import kotlin.test.Test
import kotlin.test.assertEquals

internal fun BattleResult.hash(): Long {
    var hash = -3750763034362895579L
    val values =
        events.flatMap {
            listOf(it.tick.toLong(), it.kind.ordinal.toLong(), it.source.toLong(), it.target.toLong(), it.value)
        }
    for (v in values + listOf(winner.ordinal.toLong(), ticks.toLong())) hash = (hash xor v) * 1099511628211L
    return hash
}

class GoldenTest {
    private val team =
        listOf(
            content.heroUnit("priest", 1, "h"),
            content.petUnit("moru", 2, "a"),
            content.petUnit("kkamu", 3, "b"),
            content.petUnit("rami", 1, "c"),
            content.heroUnit("mage", 1, "m").asMember(),
        )

    private fun play(
        stage: Int,
        seed: Long,
    ) = fight(team.map { it.scaled(enemyScale(stage) / 10_000) }, content.stageEnemies(stage, seed, 3), seed).hash()

    @Test
    fun `고정 시드의 결과 해시`() {
        val actual = listOf(play(1, 1), play(20, 2), play(130, 3), play(245, 4), play(380, 5), play(480, 6))
        val expected =
            listOf(
                6822464551634995701L,
                -5009531112767985031L,
                -2178449540796988533L,
                -2285124334018174397L,
                -2734906306569785121L,
                1367138379589299809L,
            )
        assertEquals(expected, actual)
    }
}
