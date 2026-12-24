package dawn.desktop.quest

import dawn.core.game.Achievement
import dawn.core.game.BossRematch
import dawn.core.game.Dungeon
import dawn.core.game.DungeonResult
import dawn.core.game.Front
import dawn.core.game.LabyrinthFinished
import dawn.core.game.MAX_KEYS
import dawn.core.game.MAX_LABYRINTHS
import dawn.core.game.Refusal
import dawn.core.game.TowerCleared
import dawn.core.game.dexCount
import dawn.core.game.quoteOf
import dawn.core.game.titles
import dawn.core.world.Land
import dawn.core.world.LandNote
import dawn.core.world.LandText
import dawn.core.world.describeHint
import dawn.core.world.describeLand
import dawn.desktop.game.ActionUi
import dawn.desktop.game.GameView
import dawn.desktop.game.action
import dawn.desktop.game.bossName
import dawn.desktop.text.Blocker
import dawn.desktop.text.Strings

internal const val LANDS = 6

/** 모험 화면과 그 아래의 화면. [adventure]가 아니면 원정 화면에서 들어감. */
enum class QuestPage(
    val adventure: Boolean,
) {
    Rematches(false),
    LastFight(false),
    Tower(true),
    Dungeons(true),
    Labyrinth(true),
    Throne(true),
    Abyss(true),
    Lands(true),
    Records(true),
    Dex(true),
}

/** 지금 난이도의 여섯 땅. [cleared]는 지역 보스를 이긴 땅, [step]은 지금 땅의 1~20칸. */
data class QuestMap(
    val difficulty: Int,
    val land: Int,
    val step: Int,
    val cleared: List<Boolean>,
)

fun questMap(game: GameView): QuestMap {
    val rule = game.content.economy.stages
    val stage = game.state.stage
    val local = (stage - 1) % rule.perDifficulty
    val first = stage - 1 - local
    return QuestMap(
        difficulty = (stage - 1) / rule.perDifficulty,
        land = local / rule.region,
        step = local % rule.region + 1,
        cleared = List(LANDS) { first + (it + 1) * rule.region in game.state.cleared },
    )
}

private fun bossWaiting(game: GameView): Boolean {
    val state = game.state
    return state.stage % game.content.economy.stages.region == 0 && state.stage !in state.cleared
}

/** 여섯 땅을 마쳐 이번 난이도의 왕좌에 오를 차례인지. */
fun throneOpen(game: GameView): Boolean {
    val state = game.state
    val per = game.content.economy.stages.perDifficulty
    return state.stage % per == 0 && state.stage in state.cleared && state.stage / per > state.thrones
}

/** 원정 앞을 막은 것. 잘 나아가고 있으면 null. */
fun blockerOf(game: GameView): Blocker? {
    val state = game.state
    return when {
        game.lineup.isEmpty() -> {
            Blocker.NoFighters
        }

        throneOpen(game) -> {
            Blocker.Throne
        }

        bossWaiting(game) && state.tickets < 1 -> {
            Blocker.NoTickets
        }

        bossWaiting(game) && !state.autoBoss -> {
            Blocker.AutoOff
        }

        bossWaiting(game) && Front.Boss in state.march.lost -> {
            if (state.march.declined == null) Blocker.LostBoss else Blocker.LowOdds
        }

        bossWaiting(game) -> {
            Blocker.WaitingBoss
        }

        Front.Stage in state.march.lost -> {
            Blocker.Stuck
        }

        else -> {
            null
        }
    }
}

/** 직접 도전 단추를 누를 수 있는지. */
fun canChallenge(game: GameView): Boolean = bossWaiting(game) && game.state.tickets > 0 && game.lineup.isNotEmpty()

/** 지역 보스 직접 도전 단추를 보일지. */
fun showChallenge(game: GameView): Boolean = bossWaiting(game)

/** 마지막 전투의 곳과 승패. 진 때는 까닭까지. 치른 전투가 없으면 null. */
fun lastFight(
    game: GameView,
    text: Strings,
): String? {
    val replay = game.state.march.replay ?: return null
    val defeat = game.state.march.defeat
    val result = if (defeat == null) text.quest.won else text.quest.lost
    return listOfNotNull(
        "${text.quest.front(replay.front)} ${replay.value}",
        result,
        defeat?.let { text.defeatText(it.code) },
    ).joinToString(" · ")
}

/** 이긴 보스 하나와 다시 싸우는 줄. */
data class RematchRow(
    val boss: String,
    val name: String,
    val detail: String,
    val enabled: Boolean,
    val icon: IconArt,
)

fun rematchRows(
    game: GameView,
    text: Strings,
): List<RematchRow> {
    val story = game.content.midBosses + game.content.landBosses
    return game.state.slain.sortedBy { story.indexOf(it) }.map { boss ->
        RematchRow(
            boss,
            bossName(game, boss, text),
            text.quest.tokens(game.state.bossTokens[boss] ?: 0),
            quoteOf(game.state, BossRematch(boss, true), game.content).refusal == null && game.lineup.isNotEmpty(),
            IconArt(bossSprite(game, boss)),
        )
    }
}

/** 모험의 목록 한 줄. */
data class AdventureRow(
    val page: QuestPage,
    val title: String,
    val caption: String,
    val icon: IconArt,
)

fun towerLocked(game: GameView) =
    quoteOf(game.state, TowerCleared(game.state.tower + 1), game.content).refusal == Refusal.Locked

fun dungeonsLocked(game: GameView) =
    quoteOf(game.state, DungeonResult(Dungeon.Gold, false), game.content).refusal == Refusal.Locked

fun labyrinthLocked(game: GameView) =
    quoteOf(game.state, LabyrinthFinished(false, game.state.collectedAt), game.content).refusal == Refusal.Locked

/** 지금 열려 있는 새 땅의 이름과 이야기. */
data class LandUi(
    val name: String,
    val step: Int,
    val story: List<String>,
)

private fun landText(
    game: GameView,
    text: Strings,
): LandText {
    val words = game.assets.names(text.locale.language).words
    return LandText(words::get, game.assets.expedition.world.parts.factions)
}

/** 만든 땅의 설명. 직접 쓴 땅이거나 읽을 수 없으면 null. */
private fun noteOf(
    game: GameView,
    land: Land,
): LandNote? = land.note ?: describeLand(land, game.assets.expedition.world)

private fun landName(
    game: GameView,
    id: String,
    text: Strings,
): String {
    game.assets
        .names(text.locale.language)
        .lands[id]
        ?.let { return it.name }
    val made =
        game.state.world
            ?.lands
            ?.firstOrNull { it.id == id }
    val name =
        when {
            made == null -> null
            text.locale.language == "ko" -> made.name
            else -> noteOf(game, made)?.let { landText(game, text).land(it.name) }
        }
    return name ?: text.quest.generatedLand(id.substringAfterLast('-'))
}

private fun storyOf(
    game: GameView,
    land: Land,
    text: Strings,
): List<String> {
    game.assets
        .names(text.locale.language)
        .lands[land.id]
        ?.let { return it.story }
    if (text.locale.language == "ko") return land.story
    val words = landText(game, text)
    val story = noteOf(game, land)?.story.orEmpty().mapNotNull(words::line)
    return story.takeIf { it.size == land.story.size }.orEmpty()
}

fun openLand(
    game: GameView,
    text: Strings,
): LandUi? {
    val land =
        game.state.world
            ?.lands
            ?.firstOrNull { !it.closed && it.id !in game.state.clearedLands } ?: return null
    return LandUi(landName(game, land.id, text), game.state.landStep, storyOf(game, land, text))
}

fun freedLands(
    game: GameView,
    text: Strings,
): List<String> = game.state.clearedLands.map { landName(game, it, text) }

/** 저장한 한국어 소문 [hints]를 [text]의 언어로 옮긴 줄. 옮길 수 없는 소문은 뺌. */
private fun hintLines(
    game: GameView,
    hints: List<String>,
    text: Strings,
): List<String> {
    if (text.locale.language == "ko") return hints
    val written = game.assets.names(text.locale.language).hints
    val words = landText(game, text)
    return hints.mapNotNull { hint ->
        written[hint] ?: (
            game.state.world
                ?.lines
                ?.get(hint) ?: describeHint(hint, game.assets.expedition.world)
        )?.let(words::line)
    }
}

/** 들은 소문. */
fun rumorLines(
    game: GameView,
    text: Strings,
): List<String> =
    hintLines(
        game,
        game.state.world
            ?.rumors
            .orEmpty()
            .map { it.hint },
        text,
    )

/** 전설로 남은 소문. */
fun legendLines(
    game: GameView,
    text: Strings,
): List<String> =
    hintLines(
        game,
        game.state.world
            ?.legends
            .orEmpty(),
        text,
    )

private fun landsCaption(
    game: GameView,
    text: Strings,
): String {
    val open = openLand(game, text)
    return when {
        open != null -> "${open.name} · ${text.quest.landStep(open.step, game.content.economy.stages.region)}"
        game.state.world == null -> text.quest.landsLocked
        else -> "${text.quest.rumors} ${rumorLines(game, text).size}"
    }
}

fun adventureRows(
    game: GameView,
    text: Strings,
): List<AdventureRow> {
    val quest = text.quest
    val state = game.state
    val content = game.content

    fun caption(page: QuestPage) =
        when (page) {
            QuestPage.Tower -> {
                if (towerLocked(game)) {
                    quest.towerLocked
                } else {
                    "${quest.floor(state.tower)} · ${quest.relics(state.relics)}"
                }
            }

            QuestPage.Dungeons -> {
                if (dungeonsLocked(game)) {
                    quest.dungeonLocked
                } else {
                    quest.keysOf(state.keys, MAX_KEYS)
                }
            }

            QuestPage.Labyrinth -> {
                if (labyrinthLocked(game)) {
                    quest.labyrinthLocked
                } else {
                    "${quest.chargesOf(state.labyrinths, MAX_LABYRINTHS)} · ${quest.passes(state.labyrinthRuns)}"
                }
            }

            QuestPage.Throne -> {
                val stars = questMap(game).cleared.count { it }
                "${quest.stars(stars)} · ${quest.gates(state.gates)}"
            }

            QuestPage.Abyss -> {
                if (state.thrones < ABYSS_THRONES) quest.abyssLocked else quest.depth(state.abyss)
            }

            QuestPage.Lands -> {
                landsCaption(game, text)
            }

            QuestPage.Records -> {
                val done = Achievement.entries.count { it.name in state.claimed }
                quest.achievedCount(done, Achievement.entries.size)
            }

            else -> {
                quest.collected(dexCount(state), content.species.size + content.beasts.size)
            }
        }

    fun title(page: QuestPage) =
        when (page) {
            QuestPage.Tower -> quest.tower
            QuestPage.Dungeons -> quest.dungeons
            QuestPage.Labyrinth -> quest.labyrinth
            QuestPage.Throne -> quest.throne
            QuestPage.Abyss -> quest.abyss
            QuestPage.Lands -> quest.newLands
            QuestPage.Records -> quest.records
            else -> quest.collection
        }
    return QuestPage.entries
        .filter {
            it.adventure
        }.map { AdventureRow(it, title(it), caption(it), adventureIcon(it, game)) }
}

/** 심연이 열리는 왕좌의 수. */
const val ABYSS_THRONES = 4

/** 던전 하나. [clear]는 이긴 던전을 지금 바로 끝내는 단추. */
data class DungeonRow(
    val dungeon: Dungeon,
    val title: String,
    val detail: String,
    val clear: ActionUi?,
)

fun dungeonRows(
    game: GameView,
    text: Strings,
): List<DungeonRow> =
    Dungeon.entries.map { dungeon ->
        val quest = text.quest
        val won = dungeon in game.state.dungeons
        val title = quest.dungeon(dungeon)
        val detail = "${quest.dungeonRewards[dungeon.ordinal]} · ${if (won) quest.cleared else quest.notCleared}"
        val command = DungeonResult(dungeon, true)
        DungeonRow(
            dungeon,
            title,
            detail,
            if (won) game.action(title, quest.clearNow, command, text.game, detail) else null,
        )
    }

data class AchievementRow(
    val name: String,
    val goal: String,
    val done: Boolean,
)

fun achievementRows(
    game: GameView,
    text: Strings,
): List<AchievementRow> =
    Achievement.entries.map {
        AchievementRow(
            text.quest.achievement(it),
            text.quest.achievementGoals[it.ordinal],
            it.name in game.state.claimed,
        )
    }

/** 모은 칭호의 이름. */
fun titleRows(
    game: GameView,
    text: Strings,
): List<String> =
    titles(game.state).map { title ->
        val value = title.substringAfter(':')
        when (title.substringBefore(':')) {
            "Land" -> text.quest.landTitle(landName(game, value, text))
            "Room" -> text.quest.roomTitle(value.toInt())
            "Abyss" -> text.quest.abyssTitle(value.toInt())
            else -> text.quest.achievement(Achievement.valueOf(title))
        }
    }
