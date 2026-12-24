package dawn.desktop.game

import dawn.core.expedition.Usage
import dawn.core.game.GameState
import dawn.core.game.Gear
import dawn.core.game.Grade
import dawn.core.game.Slot
import dawn.core.game.encodeSave
import dawn.core.usage.Tool
import dawn.desktop.AppModel
import dawn.desktop.settings.SettingsStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val HOURS_2 = 2 * 60 * 60_000L

/** 화면의 글이 기대는 진짜 원정의 일. [GameStore]를 거쳐 확인. */
class GameStoreExpeditionTest {
    private val folder = Files.createTempDirectory("expedition")
    private val idle = Usage(emptyList())

    private fun store(state: GameState): GameStore {
        folder.resolve("game.json").writeText(encodeSave(state))
        return GameStore(folder, clock = { VIEW_NOW })
    }

    private fun modelOf(game: GameStore) =
        AppModel(
            SettingsStore(folder.resolve("settings.json")),
            collect = { usageOf() },
            statusline = { emptyList() },
            clock = { VIEW_NOW },
            game = game,
            zoneOffset = { 0 },
        )

    private fun started(change: (GameState) -> GameState) = change(emptyGame().state)

    @Test
    fun `원정은 골드를 자동으로 쓰고 가방을 자동으로 정리한다`() =
        runBlocking {
            val better = Gear(1, Slot.Weapon, Grade.Epic, 0, 100.0, emptyList())
            val junk = Gear(2, Slot.Weapon, Grade.Common, 0, 100.0, emptyList())
            val kept = Gear(3, Slot.Weapon, Grade.Common, 0, 100.0, emptyList(), locked = true)
            val start =
                started {
                    it.copy(
                        gold = 1_000_000_000.0,
                        bag =
                            listOf(better, junk, kept).associateBy { g ->
                                g.id
                            },
                        nextId = 4,
                    )
                }

            val after = assertNotNull(store(start).update { play(idle, VIEW_NOW + HOURS_2) })

            assertTrue(after.training > start.training, "단련")
            assertTrue(after.gold < start.gold, "골드")
            assertEquals(1, after.heroes.getValue(Tool.Claude).gear[Slot.Weapon])
            // 마지막 정리 뒤의 사냥에서 얻은 장비는 남을 수 있음.
            assertTrue(2 !in after.bag && 3 in after.bag, "${after.bag.keys}")
        }

    @Test
    fun `결과가 오기 전에 거듭 누른 도전은 한 번만 싸운다`() =
        runBlocking {
            val game = store(started { it.copy(stage = 20, tickets = 3, training = 3_000, autoBoss = false) })
            val model = modelOf(game)
            model.refresh()
            model.challenge(null)
            val won = assertNotNull(game.state.value)

            List(3) { launch { model.challenge(won.slain.single()) } }.joinAll()

            assertEquals(won.tickets - 1, game.state.value?.tickets)
            model.challenge(won.slain.single())
            assertEquals(won.tickets - 2, game.state.value?.tickets)
        }

    @Test
    fun `결과가 바로 나와도 두 번 누름은 도전 한 번이다`() =
        runBlocking {
            val game = store(started { it.copy(stage = 20, tickets = 4, training = 3_000, autoBoss = false) })
            val model = modelOf(game)
            model.refresh()
            model.challenge(null)
            val won = assertNotNull(game.state.value)
            val first = launch { model.challenge(won.slain.single()) }
            while (game.state.value?.tickets == won.tickets) delay(1)
            delay(100)

            model.challenge(won.slain.single())

            first.join()
            assertEquals(won.tickets - 1, game.state.value?.tickets)
        }

    @Test
    fun `자동 도전을 끄면 직접 도전과 재도전으로 보스와 싸운다`() =
        runBlocking {
            val start = started { it.copy(stage = 20, tickets = 3, training = 3_000, autoBoss = false) }
            val store = store(start)

            val won = assertNotNull(store.update { challenge(null, idle, VIEW_NOW) })
            assertTrue(20 in won.cleared)

            val boss = won.slain.single()
            val again = assertNotNull(store.update { challenge(boss, idle, VIEW_NOW) })
            assertEquals(won.tickets - 1, again.tickets)
            assertEquals(1, again.bossTokens.getValue(boss) - (won.bossTokens[boss] ?: 0))
        }
}
