package dawn.desktop.game

import dawn.core.battle.BattleRules
import dawn.core.battle.BattleUnit
import dawn.core.battle.Encounter
import dawn.core.battle.abyssEnemies
import dawn.core.battle.beastUnit
import dawn.core.battle.belmor
import dawn.core.battle.dungeonEnemies
import dawn.core.battle.labyrinth
import dawn.core.battle.landEnemies
import dawn.core.battle.stageEnemies
import dawn.core.battle.towerFloor
import dawn.core.expedition.Usage
import dawn.core.expedition.teamOf
import dawn.core.game.Beast
import dawn.core.game.Front
import dawn.core.game.GameState
import dawn.core.game.Replay
import dawn.core.game.fighters
import dawn.core.statusbar.Activity
import dawn.core.usage.Tool
import dawn.core.world.Land
import dawn.core.world.WorldState
import dawn.desktop.statusbar.ActorLook
import dawn.desktop.statusbar.PartyActor
import dawn.desktop.statusbar.StatusBarPicture
import dawn.desktop.statusbar.beastKeys
import dawn.desktop.statusbar.bossArtOf
import dawn.desktop.statusbar.iconShotOf
import dawn.desktop.statusbar.landTextsOf
import dawn.desktop.statusbar.shotOf
import dawn.desktop.statusbar.spritePath
import dawn.desktop.statusbar.timeOf
import dawn.desktop.statusbar.wideStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val NOW = 20_000L * 24 * 60 * 60_000L

class ReviewDrawTest {
    private val battle = testAssets.expedition.battle
    private val state = partyState(Tool.entries.toList()).copy(stage = 480, thrones = 4)
    private val allies =
        teamOf(state, fighters(state, Tool.entries.associateWith { 1L }, emptySet()), testAssets.expedition)

    private fun view(
        foes: List<BattleUnit>,
        front: Front = Front.Stage,
        value: Int = 1,
        game: GameState = state,
        team: List<BattleUnit> = allies,
    ): GameView {
        val replay = Replay(NOW, front, value, 7, Encounter(team, foes, BattleRules(), emptyList()))
        val shown = game.copy(march = game.march.copy(replay = replay))
        return gameViewOf(shown, Usage(emptyList()), NOW, testAssets, null)
    }

    private fun picture(view: GameView): StatusBarPicture {
        val cast = view.reelCast
        val blank = ActorLook(null, null, false)
        return StatusBarPicture(
            activity = Activity.Hunting,
            frame = 0,
            number = 58,
            dark = false,
            hero = blank,
            pet = blank,
            stage = view.stage,
            sprites = cast.first().sprite to cast.getOrElse(1) { cast.first() }.sprite,
            others = cast.drop(2).map { PartyActor(it.sprite, blank) },
            reel = view.reel,
        )
    }

    private val regional = (0 until 6).flatMap { listOf("mid-" to it, "land-" to it) }

    private fun drawn(
        foes: List<BattleUnit>,
        front: Front,
        value: Int = 1,
        game: GameState = state,
    ): List<String> = checkNotNull(view(foes, front, value, game).reel).sprites.drop(allies.size)

    private fun check(
        foes: List<BattleUnit>,
        front: Front,
        boss: String? = null,
        game: GameState = state,
        value: Int = 1,
    ) = drawn(foes, front, value, game).forEachIndexed { i, sprite ->
        val unit = foes[i]
        val own = unit.id.substringBeforeLast('-').takeIf { it in beastKeys } ?: boss
        assertEquals(own, sprite, "$front $value ${unit.id}")
        assertNotNull(javaClass.getResourceAsStream(spritePath(sprite)), sprite)
    }

    /** 보스 자료의 이름과 그림. */
    private fun art(name: String): String {
        val text = checkNotNull(javaClass.getResourceAsStream("/bosses/bosses.json")).readBytes().decodeToString()
        return checkNotNull(
            Regex("\"name\": *\"${Regex.escape(name)}\",\\s*\"art\": *\"([^\"]+)\"").find(text),
            { name },
        ).groupValues[1]
    }

    private fun named(
        foes: List<BattleUnit>,
        front: Front,
        value: Int = 1,
    ) = check(
        foes,
        front,
        foes
            .first()
            .id
            .takeIf { it.substringBeforeLast('-') !in beastKeys }
            ?.let(::art),
        value = value,
    )

    @Test
    fun `모든 곳의 적은 자기 그림으로 나온다`() {
        for (stage in 1..480) named(battle.stageEnemies(stage, 5, 3), Front.Stage, stage)
        for (floor in 1..100) named(battle.towerFloor(floor, allies, 5).enemies, Front.Tower, floor)
        for (dungeon in 0..2) named(battle.dungeonEnemies(dungeon, 1), Front.Dungeon, dungeon)
        for (depth in 1..60) named(battle.abyssEnemies(depth, 5), Front.Abyss, depth)
        for (level in 0..3) {
            for (gate in 1..3) check(battle.belmor(level, gate - 1, 5), Front.Throne, "belmor", value = gate)
        }
        named(checkNotNull(battle.labyrinth(allies, 1, 9).last).encounter.enemies, Front.Labyrinth)
        for (biome in testAssets.expedition.world.parts.biomes) {
            val land =
                Land("land-40", null, 3, "만든 땅", biome.name, biome.scene, "무리", "만든 중간", "만든 보스", emptyList(), 200)
            val game = state.copy(world = WorldState(1, listOf(land)))
            for (step in listOf(1, 10, 20)) {
                val kind = if (step == 10) "mid" else "land"
                check(battle.landEnemies(land, step, 5), Front.Land, "$kind-${biome.scene}", game, step)
            }
        }
        for (land in testAssets.expedition.world.lands.values) {
            val scene =
                testAssets.expedition.world.parts.biomes
                    .first { it.name == land.biome }
                    .scene
            val opened =
                Land(
                    land.id,
                    null,
                    1,
                    land.name,
                    land.biome,
                    scene,
                    land.faction,
                    land.mid,
                    land.boss,
                    emptyList(),
                    200,
                )
            val game = state.copy(world = WorldState(1, listOf(opened)))
            for (step in listOf(10, 20)) {
                val foes = battle.landEnemies(opened, step, 5)
                check(foes, Front.Land, art(foes.single().id), game, step)
            }
        }
        assertEquals(regional.size, (0 until 6).flatMap { listOf(bossArtOf(it, true), bossArtOf(it, false)) }.size)
    }

    @Test
    fun `거울 시련의 여덟 적은 모두 보이고 효과와 숫자는 그 유닛의 것이다`() {
        val floor = 11 + 10
        val more = List(8 - allies.size) { battle.beastUnit(beastKeys.first(), "beast:${it + 1}") }
        val team = (allies + more).map { it.scaled(5_000) }
        val encounter = battle.towerFloor(floor, team, 5)
        assertEquals(8, encounter.enemies.size)
        val shown = view(encounter.enemies, Front.Tower, floor, team = team)
        val reel = checkNotNull(shown.reel)
        assertEquals((team.size until team.size + 8).toList(), reel.foes)
        val still = (0 until reel.length).map { shotOf(picture(shown), it, 10) }
        assertTrue(
            still.all {
                it.foes.size == 8 && it.foes
                    .map { f -> f.x to f.y }
                    .distinct()
                    .size == 8
            },
        )
        assertTrue(reel.beats.any { it.actor in reel.foes.drop(3) })
        val base = picture(shown)
        (0 until reel.length).forEach { frame ->
            val beat = reel.beats.getOrNull(reel.timeOf(frame).beat) ?: return@forEach
            if (beat.actor !in reel.foes) return@forEach
            val foe = iconShotOf(base.copy(frame = frame), wideStage).foe
            assertEquals(reel.sprites[beat.actor], foe?.sprite, "$frame")
        }
    }

    @Test
    fun `새 땅의 글은 언어마다 한 번만 읽는다`() {
        listOf("ko", "en", "ja").forEach { assertSame(landTextsOf(it), landTextsOf(it), it) }
    }

    @Test
    fun `아군이 없는 기록은 보여 주지 않는다`() {
        assertNull(view(battle.stageEnemies(3, 5, 3), team = emptyList()).reel)
    }

    @Test
    fun `놓아준 마물도 싸울 때의 모습으로 남는다`() {
        val species = beastKeys.toList()[5]
        val caught = state.copy(beasts = mapOf(1 to Beast(1, species, 1)))
        val beast = battle.beastUnit(species, "beast:1")
        val released =
            view(battle.stageEnemies(3, 5, 3), game = caught.copy(beasts = emptyMap()), team = allies + beast)
        assertEquals(species, released.reelCast.last().sprite)
    }
}
