package dawn.desktop.village

import dawn.core.game.AssignJob
import dawn.core.game.BuyTraining
import dawn.core.game.EquipAccessory
import dawn.core.game.EquipWorkTool
import dawn.core.game.Facility
import dawn.core.game.FeedBeast
import dawn.core.game.GameCommand
import dawn.core.game.GetWorkTool
import dawn.core.game.InvestProject
import dawn.core.game.LockBeast
import dawn.core.game.OfferLighthouse
import dawn.core.game.Release
import dawn.core.game.SetSpending
import dawn.core.game.Sink
import dawn.core.game.SpendStyle
import dawn.core.game.TrainBeast
import dawn.core.game.UpgradeFacility
import dawn.core.game.beastLevel
import dawn.core.game.facilityLevel
import dawn.core.game.jobSlots
import dawn.core.game.penSize
import dawn.core.game.placeWorkers
import dawn.core.game.quoteOf
import dawn.core.game.releaseOthers
import dawn.core.game.situationAt
import dawn.core.game.splitPreset
import dawn.core.game.wage
import dawn.core.game.workToolKey
import dawn.desktop.game.ActionUi
import dawn.desktop.game.GameView
import dawn.desktop.game.action
import dawn.desktop.game.amountText
import dawn.desktop.team.PickUi
import dawn.desktop.text.Strings

private fun situationOf(game: GameView) =
    situationAt(game.state.seed, game.state.collectedAt, game.zoneOffset, game.content)

private fun beastName(
    game: GameView,
    id: Int,
    text: Strings,
): String {
    val beast = game.state.beasts.getValue(id)
    val lore =
        game.assets
            .names(text.locale.language)
            .beasts
            .first { it.key == beast.species }
    return "${lore.names.first()} ★${beast.stars}"
}

/** 지금의 시간대, 날씨, 마을 소식. */
fun situationText(
    game: GameView,
    text: Strings,
): String {
    val terms = game.assets.names(text.locale.language).terms
    val now = situationOf(game)
    return listOf(now.time, now.weather, now.news).joinToString(" · ") { terms[it] ?: it }
}

/** 일 하나에 보낼 마물. 자동이 처음이고 지금 일하는 마물과 버는 골드를 함께 적음. */
fun jobPicks(
    game: GameView,
    text: Strings,
): List<PickUi> {
    val terms = game.assets.names(text.locale.language).terms
    val situation = situationOf(game)
    val placed = placeWorkers(game.state, situation, game.content)
    val ids =
        game.state.beasts.keys
            .sorted()
    val options = listOf(text.auto) + ids.map { beastName(game, it, text) }
    return game.content.economy.jobs.list.map { job ->
        val pinned = game.state.pinnedJobs[job.name]
        val worker = placed[job.name]?.let { game.state.beasts[it] }
        val note =
            if (worker == null) {
                text.game.noWorker
            } else {
                val gold = wage(game.state, worker, job, situation, game.content)
                "${beastName(game, worker.id, text)} · ${text.game.wage(amountText(gold, text.locale))}"
            }
        PickUi(
            terms[job.name] ?: job.name,
            options,
            pinned?.let { ids.indexOf(it) + 1 } ?: 0,
            listOf<GameCommand?>(pinned?.let { AssignJob(it, null) }) + ids.map { AssignJob(it, job.name) },
            note,
        ).offered(game)
    }
}

/** 일자리와 우리의 수. 마물이 열리기 전에는 열리는 레벨. */
fun workLine(
    game: GameView,
    text: Strings,
): String {
    val slots = jobSlots(game.state, game.content)
    if (slots == 0) return text.game.beastsLater(game.content.economy.monster.openLevel)
    return "${text.game.workingAt} $slots · ${text.game.villageTabs[1]} ${game.state.beasts.size}/${penSize(
        game.state,
    )}"
}

/** 마물 목록의 한 줄. */
data class BeastRow(
    val id: Int,
    val title: String,
    val caption: String,
    val picture: String,
)

fun beastRows(
    game: GameView,
    text: Strings,
): List<BeastRow> {
    val placed = placeWorkers(game.state, situationOf(game), game.content).entries.associate { it.value to it.key }
    val terms = game.assets.names(text.locale.language).terms
    return game.state.beasts.values
        .sortedWith(compareByDescending<dawn.core.game.Beast> { it.stars }.thenBy { it.id })
        .map { beast ->
            val caption =
                listOfNotNull(
                    text.game.level(beastLevel(game.state, beast, game.content)),
                    placed[beast.id]?.let { terms[it] ?: it },
                    text.game.locked.takeIf { beast.locked },
                )
            BeastRow(
                beast.id,
                "${beastName(game, beast.id, text)} #${beast.id}",
                caption.joinToString(" · "),
                beast.species,
            )
        }
}

fun beastActions(
    game: GameView,
    id: Int,
    text: Strings,
): List<ActionUi> {
    val beast = game.state.beasts[id] ?: return emptyList()
    val words = text.game
    val others = releaseOthers(game.state, id)
    val going =
        if (others.isEmpty()) {
            words.releaseHint
        } else {
            words.released(others.joinToString(", ") { "${beastName(game, it, text)} #$it" })
        }
    val lock = if (beast.locked) words.unlock else words.lockBeast
    return buildList {
        add(game.action(lock, lock, LockBeast(id, !beast.locked), words))
        add(game.action(words.train, words.train, TrainBeast(id), words))
        add(game.action(words.feed, words.feed, FeedBeast(id), words))
        add(game.action(words.release, words.release, Release(id, others), words, going))
        game.state.workTools.keys
            .filter { it != beast.tool }
            .forEach { key ->
                val (job, tier) = key.split("/")
                val name = game.assets.names(text.locale.language).terms[job] ?: job
                val title = "$name · ${words.tier(tier.toInt())}"
                add(game.action(title, words.equip, EquipWorkTool(id, key), words))
            }
        game.state.accessories.keys
            .filter { it != beast.accessory }
            .forEach { key ->
                val element = key.substringBefore('/')
                val shown = game.assets.names(text.locale.language).elements[element] ?: element
                val kind =
                    dawn.core.game.AccessoryKind
                        .valueOf(key.substringAfter('/'))
                val command = EquipAccessory(dawn.core.game.beastRef(id), key)
                add(game.action("$shown · ${words.accessoryKind(kind)}", words.equip, command, words))
            }
    }
}

fun facilityActions(
    game: GameView,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    return Facility.entries.map {
        val title = "${words.facility(it)} · ${words.facilityLevel(facilityLevel(game.state, it))}"
        game.action(title, words.upgrade, UpgradeFacility(it), words)
    }
}

fun trainingAction(
    game: GameView,
    text: Strings,
): ActionUi = game.action(text.game.training(game.state.training), text.game.trainNow, BuyTraining, text.game)

/** 지금 배분과 같은 정해 둔 방식의 순서. 직접 정한 비율이면 -1. */
fun splitSelected(game: GameView): Int =
    if (game.state.split.isEmpty()) {
        0
    } else {
        SpendStyle.entries.indexOfFirst { splitPreset(it, game.content) == game.state.split }
    }

fun splitCommand(
    game: GameView,
    style: SpendStyle,
): GameCommand = SetSpending(splitPreset(style, game.content), game.state.reserve)

/** 사용처마다의 비율과 모아 둔 몫. */
fun shareLines(
    game: GameView,
    text: Strings,
): List<Pair<String, String>> {
    val split = game.state.split.ifEmpty { splitPreset(SpendStyle.Balanced, game.content) }
    return Sink.entries.map { sink ->
        val share = kotlin.math.round((split[sink] ?: 0.0) * 100).toInt()
        val purse = text.game.purse(amountText(game.state.purses[sink] ?: 0.0, text.locale))
        "${text.game.sink(sink)} $share%" to purse
    }
}

private val reserves = listOf(0.0, 1_000.0, 10_000.0, 100_000.0, 1_000_000.0)

fun reservePick(
    game: GameView,
    text: Strings,
): PickUi {
    val values = (reserves + game.state.reserve).distinct().sorted()
    return PickUi(
        text.game.reserve,
        values.map { if (it == 0.0) text.game.noReserve else text.game.reserveOf(amountText(it, text.locale)) },
        values.indexOf(game.state.reserve),
        values.map { SetSpending(game.state.split, it) },
    )
}

/** 마을 사업과 등대. */
fun investActions(
    game: GameView,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    return listOf(
        game.action(words.projects(game.state.projects), words.invest, InvestProject(game.state.gold), words),
        game.action(words.lighthouse(game.state.lighthouse), words.offer, OfferLighthouse, words),
    )
}

private const val SHARE_STEP = 5
private const val WHOLE = 100

/** 자동 배분의 몫 하나씩. 다른 몫을 뺀 나머지까지만 고름. */
fun sharePicks(
    game: GameView,
    text: Strings,
): List<PickUi> {
    val split = game.state.split.ifEmpty { splitPreset(SpendStyle.Balanced, game.content) }
    val percents = Sink.entries.associateWith { kotlin.math.round((split[it] ?: 0.0) * WHOLE).toInt() }
    return Sink.entries.map { sink ->
        val now = percents.getValue(sink)
        val most = (WHOLE - percents.values.sum() + now).coerceAtLeast(0)
        val values = ((0..most step SHARE_STEP) + now).distinct().sorted()
        PickUi(
            text.game.sink(sink),
            values.map { "$it%" },
            values.indexOf(now),
            values.map { SetSpending(split + (sink to it.toDouble() / WHOLE), game.state.reserve) },
        )
    }
}

/** 일 [index]의 작업 도구. 있는 단계마다 사기와 만들기. */
fun toolActions(
    game: GameView,
    index: Int,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    val job =
        game.content.economy.jobs.list[index]
            .name
    val name = game.assets.names(text.locale.language).terms[job] ?: job
    return generateSequence(1) { it + 1 }
        .takeWhile { quoteOf(game.state, GetWorkTool(job, it, false), game.content).price != null }
        .flatMap { tier ->
            val owned = game.state.workTools[workToolKey(job, tier)] ?: 0
            val title = "$name · ${words.tier(tier)} · ${words.owned(owned)}"
            listOf(
                game.action(title, words.buy, GetWorkTool(job, tier, false), words),
                game.action(title, words.craft, GetWorkTool(job, tier, true), words),
            )
        }.toList()
}
