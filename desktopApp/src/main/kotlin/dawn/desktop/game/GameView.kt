package dawn.desktop.game

import dawn.core.battle.BattleUnit
import dawn.core.battle.DefeatCode
import dawn.core.expedition.Usage
import dawn.core.expedition.screen
import dawn.core.expedition.teamOf
import dawn.core.game.Enhance
import dawn.core.game.Front
import dawn.core.game.GameCommand
import dawn.core.game.GameContent
import dawn.core.game.GameState
import dawn.core.game.Price
import dawn.core.game.Replay
import dawn.core.game.enhanceOdds
import dawn.core.game.petLevel
import dawn.core.game.petStage
import dawn.core.game.quoteOf
import dawn.core.usage.Tool
import dawn.core.world.Land
import dawn.desktop.statusbar.Reel
import dawn.desktop.statusbar.beastKeys
import dawn.desktop.statusbar.bossArtNamed
import dawn.desktop.statusbar.bossArtOf
import dawn.desktop.statusbar.reelOf
import dawn.desktop.statusbar.spriteKeysOf
import dawn.desktop.text.GameStrings
import dawn.desktop.text.Strings
import java.text.NumberFormat
import java.util.Locale

/** 장면에 서는 캐릭터 하나. 도구의 캐릭터가 아니면 [tool]은 null. */
data class CastMember(
    val sprite: String,
    val tool: Tool? = null,
)

/**
 * 게임 화면과 장면이 그리는 지금의 원정. [lineup]은 지금 편성, [reelCast]는 마지막 전투에 나간 편성.
 *
 * 둘 다 원정대장, 메인 환수, 나머지 순서.
 */
data class GameView(
    val state: GameState,
    val assets: GameAssets,
    /** 현지 날짜를 나누는 시차(밀리초). */
    val zoneOffset: Long = 0,
    val stage: Int = state.stage,
    val lineup: List<CastMember> = emptyList(),
    val reelCast: List<CastMember> = emptyList(),
    val reel: Reel? = null,
    val replay: Replay? = null,
    val defeat: DefeatCode? = null,
) {
    val content: GameContent get() = assets.content
}

/** 새 땅의 칸 수. 마지막 칸이 땅 보스. */
private const val LAND_STEPS = 20

private fun toolOf(unit: BattleUnit): Tool? = Tool.entries.firstOrNull { unit.id == "hero:$it" }

/** [unit]의 그림 이름. 마물은 `계열-번호`, 보스는 `art`. `art`가 없는 옛 기록만 이름으로 찾음. */
private fun spriteOf(
    unit: BattleUnit,
    state: GameState,
    assets: GameAssets,
    heroes: Map<Tool, Pair<String, String>>,
    land: Int,
): String {
    val kind = unit.id.substringBefore(':')
    val key = unit.id.substringAfter(':')
    return when (kind) {
        "hero" -> {
            toolOf(unit)?.let { heroes[it]?.first ?: spriteKeysOf(it).first } ?: spriteKeysOf(Tool.Claude).first
        }

        "pet" -> {
            val stage = state.pets[key]?.let { petStage(petLevel(state, it, assets.content)) } ?: 1
            "$key-$stage"
        }

        "beast" -> {
            unit.art ?: key.toIntOrNull()?.let { state.beasts[it]?.species } ?: beastKeys.first()
        }

        else -> {
            unit.art
                ?: unit.id.substringBeforeLast('-').takeIf { it in beastKeys }
                ?: bossArtNamed(unit.id)
                ?: bossArtOf(land, mid = false)
        }
    }
}

/** 원정대장, 환수, 나머지 순서. */
private fun cast(
    units: List<BattleUnit>,
    sprite: (BattleUnit) -> String,
): List<CastMember> {
    val leader = units.firstOrNull { toolOf(it) != null }
    val pet = units.firstOrNull { toolOf(it) == null }
    return (listOfNotNull(leader, pet) + units.filter { it !== leader && it !== pet })
        .map { CastMember(sprite(it), toolOf(it)) }
}

/** [step]째 칸을 싸운 새 땅. 땅 보스를 이긴 직후에는 방금 끝낸 땅. */
private fun landOf(
    state: GameState,
    step: Int,
): Land? {
    val lands = state.world?.lands ?: return null
    val cleared = lands.lastOrNull { it.id in state.clearedLands }
    if (state.landStep == 0 && step == LAND_STEPS && cleared != null) return cleared
    return lands.firstOrNull { it.id !in state.clearedLands } ?: cleared
}

/** `advance`한 [state]의 화면 값. 전투 기록은 [previous]와 같으면 다시 만들지 않음. */
fun gameViewOf(
    state: GameState,
    usage: Usage,
    now: Long,
    assets: GameAssets,
    previous: GameView?,
    zoneOffset: Long = 0,
): GameView {
    val screen = screen(state, usage, now, now, assets.expedition)
    val heroes = spritesOf(state, assets)

    fun sprite(unit: BattleUnit) = spriteOf(unit, state, assets, heroes, screen.land)
    val replay = screen.replay
    val allies = replay?.encounter?.allies.orEmpty()
    val reelCast = cast(allies, ::sprite)
    val same = previous != null && previous.replay == replay && previous.reelCast == reelCast
    val fought = replay?.takeIf { it.front == Front.Land }?.let { landOf(state, it.value) }
    return GameView(
        state,
        assets,
        zoneOffset,
        screen.stage,
        cast(teamOf(state, screen.fighters, assets.expedition), ::sprite),
        reelCast,
        if (same) previous.reel else replay?.takeIf { allies.isNotEmpty() }?.let { reelOf(it, fought, ::sprite) },
        replay,
        screen.defeat,
    )
}

/** 화면에 보일 명령 하나. [detail]은 가격과 거절되는 까닭. */
data class ActionUi(
    val title: String,
    val detail: String,
    val button: String,
    val enabled: Boolean,
    val command: GameCommand,
)

/** 성공 확률을 적고, 실패할 수 있으면 실패의 결과도 적는 강화 줄. */
fun GameView.enhanceAction(
    title: String,
    command: Enhance,
    text: GameStrings,
): ActionUi {
    val odds = state.heroes[command.tool]?.let { enhanceOdds(it, command.slot) }
    val detail = odds?.let(text::enhanceOdds).orEmpty()
    return action(title, text.enhance, command, text, detail)
}

/** [command]의 가격과 지금 가능한지. 규칙은 모두 [quoteOf]의 답. */
fun GameView.action(
    title: String,
    button: String,
    command: GameCommand,
    text: GameStrings,
    detail: String = "",
): ActionUi {
    val quote = quoteOf(state, command, content)
    val parts =
        listOf(detail, quote.price?.let { priceText(it, text) }.orEmpty(), quote.refusal?.let(text::refusal).orEmpty())
    return ActionUi(title, parts.filter { it.isNotEmpty() }.joinToString(" · "), button, quote.refusal == null, command)
}

private const val COMPACT_FROM = 10_000

/** 만 단위부터 줄여 쓰는 수. 가진 것과 버는 것은 버리고, 드는 값은 [cost]로 올림. */
fun amountText(
    amount: Double,
    locale: Locale,
    cost: Boolean = false,
): String {
    val format =
        if (amount < COMPACT_FROM) {
            NumberFormat.getIntegerInstance(locale)
        } else {
            NumberFormat.getCompactNumberInstance(locale, NumberFormat.Style.SHORT).apply { maximumFractionDigits = 1 }
        }
    format.roundingMode = if (cost) java.math.RoundingMode.UP else java.math.RoundingMode.DOWN
    return format.format(amount)
}

fun priceText(
    price: Price,
    text: GameStrings,
): String =
    buildList {
        if (price.gold > 0) add(text.gold(amountText(price.gold, text.locale, cost = true)))
        if (price.stones > 0) add(text.stones(price.stones))
        price.materials.forEach { (material, count) -> add("${text.material(material)} $count") }
        if (price.books > 0) add(text.books(price.books))
        if (price.shards > 0) add(text.shards(price.shards))
        if (price.tickets > 0) add(text.tickets(price.tickets))
        if (price.tokens > 0) add(text.tokens(price.tokens))
        if (price.keys > 0) add(text.keys(price.keys))
    }.joinToString(", ")

/** 화면에 보일 보스 이름. 이야기의 보스가 아니면 식별자 그대로. */
fun bossName(
    game: GameView,
    boss: String,
    text: Strings,
): String {
    val story = game.content.midBosses + game.content.landBosses
    val index = story.indexOf(boss)
    return if (index < 0) {
        boss
    } else {
        game.assets
            .names(text.locale.language)
            .bosses[index]
            .names
            .first()
    }
}
