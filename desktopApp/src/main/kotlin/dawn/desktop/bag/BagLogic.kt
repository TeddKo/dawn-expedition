package dawn.desktop.bag

import dawn.core.game.AccessoryKind
import dawn.core.game.BuyAccessory
import dawn.core.game.BuyBack
import dawn.core.game.BuyGear
import dawn.core.game.BuyItem
import dawn.core.game.ChooseReforge
import dawn.core.game.Combine
import dawn.core.game.Consumable
import dawn.core.game.CraftFromTokens
import dawn.core.game.CraftItem
import dawn.core.game.Enhance
import dawn.core.game.Equip
import dawn.core.game.Gear
import dawn.core.game.Grade
import dawn.core.game.LockGear
import dawn.core.game.Material
import dawn.core.game.Melt
import dawn.core.game.Option
import dawn.core.game.RefineStones
import dawn.core.game.Reforge
import dawn.core.game.SET_SLOTS
import dawn.core.game.Sell
import dawn.core.game.SellMaterial
import dawn.core.game.Summon
import dawn.core.game.accessoryKey
import dawn.core.game.materialPrice
import dawn.core.game.sellPrice
import dawn.core.game.shopOffers
import dawn.core.usage.Tool
import dawn.desktop.game.ActionUi
import dawn.desktop.game.GameView
import dawn.desktop.game.action
import dawn.desktop.game.amountText
import dawn.desktop.game.bossName
import dawn.desktop.game.enhanceAction
import dawn.desktop.quest.IconArt
import dawn.desktop.text.Strings

/** 가방의 장비 한 줄. */
data class GearRow(
    val id: Int,
    val title: String,
    val caption: String,
    val icon: IconArt,
)

private fun wearers(game: GameView): Map<Int, Tool> =
    game.state.heroes.entries
        .flatMap { (tool, hero) -> hero.gear.values.map { it to tool } }
        .toMap()

private fun optionText(
    option: Option,
    text: Strings,
) = text.game.percent(text.game.modifier(option.modifier), option.value)

/** 등급, 부위, 지역으로 만든 장비 이름. */
fun gearTitle(
    gear: Gear,
    text: Strings,
): String = "${text.game.grade(gear.grade)} ${text.game.slot(gear.slot)} · ${text.regionPath(gear.region)}"

/** 착용한 것, 높은 등급의 순서. 이름이 같은 장비는 번호로 구별. */
fun gearRows(
    game: GameView,
    text: Strings,
): List<GearRow> {
    val worn = wearers(game)
    return game.state.bag.values
        .sortedWith(
            compareBy<Gear>({ it.id !in worn }).thenByDescending { it.grade }.thenBy { it.slot }.thenBy { it.id },
        ).map { gear ->
            GearRow(
                gear.id,
                "${text.game.grade(
                    gear.grade,
                )} ${text.game.slot(gear.slot)} #${gear.id} · ${text.regionPath(gear.region)}",
                gearCaption(game, gear, text, worn),
                IconArt("item:${gear.slot.name.lowercase()}"),
            )
        }
}

/** 착용한 원정대원, 잠금, 옵션을 이은 장비의 설명. */
fun gearCaption(
    game: GameView,
    gear: Gear,
    text: Strings,
    worn: Map<Int, Tool> = wearers(game),
): String =
    (
        listOfNotNull(
            worn[gear.id]?.let {
                text.game.wornBy(
                    game.state.heroes
                        .getValue(it)
                        .name,
                )
            },
            text.game.locked.takeIf { gear.locked },
        ) + gear.options.map { optionText(it, text) }
    ).joinToString(" · ")

/** 합성 한 번에 들어가는 장비의 수. 합성이 없으면 0. */
fun combineCount(game: GameView): Int =
    game.content.economy.items
        .firstNotNullOfOrNull { it.combine?.count } ?: 0

/** 합성에 함께 넣을 수 있는 장비. 잠그지 않고 착용하지 않은 같은 등급이며, 낮은 지역과 낮은 값부터. */
fun combineCandidates(
    game: GameView,
    gear: Gear,
): List<Gear> {
    val worn = wearers(game)
    return game.state.bag.values
        .filter { it.id != gear.id && it.grade == gear.grade && !it.locked && it.id !in worn }
        .sortedWith(compareBy({ it.region }, { it.worth }, { it.id }))
}

/** 번호까지 적은 장비 이름. */
fun numberedTitle(
    gear: Gear,
    text: Strings,
): String = "${gearTitle(gear, text)} #${gear.id}"

/** [ids]를 합치는 줄. 들어가는 장비를 모두 적음. */
fun combineAction(
    game: GameView,
    ids: List<Int>,
    text: Strings,
): ActionUi {
    val words = text.game
    val names = ids.mapNotNull { game.state.bag[it] }.joinToString(", ") { numberedTitle(it, text) }
    val title = words.combineTitle(combineCount(game))
    return game.action(title, words.combine, Combine(ids), words, words.combineWith(names))
}

/** 장비 하나에 할 수 있는 일. 지금 착용한 캐릭터와 지금의 잠금 상태는 다시 권하지 않음. */
fun gearActions(
    game: GameView,
    id: Int,
    text: Strings,
    now: Long,
): List<ActionUi> {
    val gear = game.state.bag[id] ?: return emptyList()
    val words = text.game
    val wearer = wearers(game)[id]
    return buildList {
        // 착용한 장비는 옮기기, 팔기, 분해, 합성을 엔진이 받지 않아 두지 않음.
        if (wearer == null) {
            game.state.heroes.forEach { (tool, hero) ->
                add(game.action(words.equipOn(hero.name), words.equip, Equip(tool, id), words))
            }
        }
        val lockLabel = if (gear.locked) words.unlock else words.lock
        add(game.action(lockLabel, lockLabel, LockGear(id, !gear.locked), words))
        if (wearer != null) {
            val level =
                game.state.heroes
                    .getValue(wearer)
                    .enhance[gear.slot] ?: 0
            val title = "${words.enhance} ${words.enhanced(level)}"
            add(game.enhanceAction(title, Enhance(wearer, gear.slot), words))
        }
        if (wearer == null) {
            val price = words.gold(amountText(sellPrice(game.state, gear, game.content), words.locale))
            add(game.action(words.sell, words.sell, Sell(id), words, "+$price"))
            add(game.action(words.melt, words.melt, Melt(id), words, numberedTitle(gear, text)))
        }
        val pending = gear.reforged
        if (pending != null) {
            val option = optionText(pending.option, text)
            add(game.action(words.reforged(option), words.takeNew, ChooseReforge(id, true), words))
            add(game.action(words.keepOld, words.keepOld, ChooseReforge(id, false), words))
        } else {
            gear.options.forEachIndexed { index, option ->
                val title = words.reforge(optionText(option, text))
                add(game.action(title, words.reforgeButton, Reforge(id, index), words))
            }
        }
        if (wearer == null && gear.grade < Grade.Mythic) {
            val others = combineCandidates(game, gear).take((combineCount(game) - 1).coerceAtLeast(0))
            add(combineAction(game, listOf(id) + others.map { it.id }, text))
        }
    }
}

/** 방금 판 장비. */
fun soldActions(
    game: GameView,
    text: Strings,
): List<ActionUi> =
    game.state.sold.asReversed().map {
        game.action(gearTitle(it.gear, text), text.game.buyBack, BuyBack(it.gear.id), text.game)
    }

fun summonAction(
    game: GameView,
    text: Strings,
): ActionUi = game.action(text.game.summon, text.game.summon, Summon, text.game)

/** 물약과 부적. 가진 수와 사기, 만들기. */
fun consumableActions(
    game: GameView,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    return Consumable.entries.flatMap { item ->
        val title = "${words.consumable(item)} · ${words.owned(game.state.items[item] ?: 0)}"
        listOf(
            game.action(title, words.buy, BuyItem(item), words),
            game.action(title, words.craft, CraftItem(item), words),
        ).filterIndexed { index, action -> index == 0 || action.enabled }
    }
}

/** 재료와 모두 파는 값. */
fun materialActions(
    game: GameView,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    val now = game.state.collectedAt
    return Material.entries.map { material ->
        val count = (game.state.materials[material] ?: 0.0).toInt()
        val gain = count * materialPrice(game.state, material, now, game.content)
        val title = "${words.material(material)} · ${words.owned(count)}"
        val detail = "+${words.gold(amountText(gain, words.locale))}"
        game.action(title, words.sellAll, SellMaterial(material, count, now), words, detail)
    }
}

/** 속성과 유형마다의 동료 장신구. */
fun accessoryActions(
    game: GameView,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    val terms = game.assets.names(text.locale.language).elements
    return terms.flatMap { (element, shown) ->
        AccessoryKind.entries.map { kind ->
            val key = accessoryKey(element, kind)
            val owned = words.owned(game.state.accessories[key] ?: 0)
            val title = "$shown · ${words.accessoryKind(kind)} · $owned"
            game.action(title, words.buy, BuyAccessory(key), words)
        }
    }
}

/** 상점과 떠돌이 상인의 장비. [now]는 상점이 바뀌는 때를 정함. */
fun shopActions(
    game: GameView,
    text: Strings,
    now: Long,
): List<ActionUi> {
    val words = text.game
    return shopOffers(game.state, now, game.content).map { offer ->
        val title = "${words.grade(offer.grade)} ${words.slot(offer.slot)} · ${text.regionPath(offer.region)}"
        val detail = if (offer.merchant) text.quest.merchant else ""
        game.action(title, words.buy, BuyGear(offer.id, now), words, detail)
    }
}

/** 증표를 가진 보스와 그 이름. */
fun tokenBosses(
    game: GameView,
    text: Strings,
): List<Pair<String, String>> =
    game.state.bossTokens
        .filterValues { it > 0 }
        .map { (boss, count) -> boss to "${bossName(game, boss, text)} · ${text.quest.tokens(count)}" }

fun tokenActions(
    game: GameView,
    boss: String,
    grade: Grade,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    return SET_SLOTS.sorted().map { slot ->
        val title = "${words.grade(grade)} ${words.slot(slot)}"
        game.action(title, words.craft, CraftFromTokens(boss, slot, grade), words)
    }
}

private val refineCounts = listOf(1, 5, 20)

fun refineActions(
    game: GameView,
    text: Strings,
): List<ActionUi> =
    refineCounts.map {
        game.action(text.quest.refineCount(it), text.quest.refine, RefineStones(it), text.game)
    }
