package dawn.core.game

import dawn.core.battle.TOP_FLOOR

/** 명령이 거절되는 까닭. 화면이 언어별 문구로 바꾸는 코드. */
enum class Refusal {
    NotStarted,
    NotFound,
    Locked,
    Maxed,
    AlreadyDone,
    InUse,
    BagFull,
    Gold,
    Stones,
    Materials,
    Shards,
    Tickets,
    Tokens,
    Keys,
    Charges,
    Books,
    Stock,
    Count,
    Mismatch,
    Invalid,

    /** 잠가 둔 것. */
    Kept,

    /** 팔거나 분해할 수 없는 신화 장비. */
    Mythic,
}

/** 명령 하나에 드는 것. */
data class Price(
    val gold: Double = 0.0,
    val stones: Int = 0,
    val materials: Map<Material, Int> = emptyMap(),
    val books: Int = 0,
    val shards: Int = 0,
    val tickets: Int = 0,
    val tokens: Int = 0,
    val keys: Int = 0,
)

/** [price]는 가격이 없거나 지금 정할 수 없으면 null, [refusal]은 지금 적용할 수 있으면 null. */
data class Quote(
    val price: Price?,
    val refusal: Refusal?,
)

/** 명령의 가격과 지금 거절되는 까닭. 상태는 바꾸지 않음. */
fun quoteOf(
    state: GameState,
    command: GameCommand,
    content: GameContent,
): Quote {
    if (state.heroes.isEmpty() && command !is FirstRun) return Quote(null, Refusal.NotStarted)
    val before = rewind(state, command)
    val price = priceOf(before, command, content)
    if (reduce(state, command, content) != before) return Quote(price, null)
    return Quote(price, refusalOf(before, command, price, content))
}

private fun gold(amount: Double?): Price? = amount?.let { Price(gold = it) }

private fun priceOf(
    state: GameState,
    command: GameCommand,
    content: GameContent,
): Price? =
    when (command) {
        BuyTraining -> {
            gold(trainingCost(state, content))
        }

        is UpgradeFacility -> {
            gold(facilityCost(state, command.facility, content))
        }

        is InvestProject -> {
            gold(minOf(command.gold, projectCost(state, content)))
        }

        OfferLighthouse -> {
            gold(lighthouseCost(state, content))
        }

        is TrainSkill -> {
            state.heroes[command.tool]?.let { Price(gold = skillCost(state, skillLevel(it), content), books = 1) }
        }

        is BuyItem -> {
            gold(itemPrice(state, command.item, content) * command.count)
        }

        is CraftItem -> {
            Price(gold = craftCost(state, command, content), materials = craftNeeds(command))
        }

        is GetWorkTool -> {
            workToolCost(state, command, content)?.let { Price(gold = it, materials = workToolNeeds(command)) }
        }

        is BuyGear -> {
            gold(shopOffers(state, command.now, content).firstOrNull { it.id == command.offer }?.price)
        }

        is BuyBack -> {
            gold(state.sold.firstOrNull { it.gear.id == command.id }?.price)
        }

        is Enhance -> {
            enhanceCost(state, command.tool, command.slot, content)?.let { Price(gold = it.gold, stones = it.stones) }
        }

        is Reforge -> {
            gold(state.bag[command.id]?.let { reforgeCost(state, it, content) })
        }

        is Combine -> {
            val from = command.ids.firstOrNull()?.let { state.bag[it]?.grade }
            gold(from?.let { combineRule(it, content) }?.let { it.fee * goldPerHour(state, content) })
        }

        is CombineRunes -> {
            gold(runeCost(state, content))
        }

        is BuyAccessory -> {
            gold(accessoryCost(state, content))
        }

        is TrainBeast -> {
            gold(state.beasts[command.id]?.let { trainBeastCost(state, it, content) })
        }

        Summon -> {
            Price(shards = SUMMON_SHARDS)
        }

        is RerollTraits -> {
            Price(shards = REROLL_SHARDS)
        }

        is CraftFromTokens -> {
            tokenCost(command.grade)?.let { Price(tokens = it) }
        }

        is RefineStones -> {
            Price(materials = mapOf(Material.Ore to command.count * ORE_PER_STONE))
        }

        is BossRematch -> {
            Price(tickets = 1)
        }

        is DungeonResult -> {
            Price(keys = 1)
        }

        else -> {
            null
        }
    }

private fun shortOf(
    state: GameState,
    command: GameCommand,
    price: Price,
): Refusal? {
    val boss = (command as? CraftFromTokens)?.boss
    return when {
        state.gold < price.gold -> Refusal.Gold
        state.stones < price.stones -> Refusal.Stones
        price.materials.any { (material, need) -> (state.materials[material] ?: 0.0) < need } -> Refusal.Materials
        state.books < price.books -> Refusal.Books
        state.shards < price.shards -> Refusal.Shards
        state.tickets < price.tickets -> Refusal.Tickets
        (state.bossTokens[boss] ?: 0) < price.tokens -> Refusal.Tokens
        state.keys < price.keys -> Refusal.Keys
        else -> null
    }
}

private fun refusalOf(
    state: GameState,
    command: GameCommand,
    price: Price?,
    content: GameContent,
): Refusal? {
    if (command is Settle || command is Collect || command is Activity) return null
    if (command is Tidy || command == AutoSpend || command is WindowEnded) return null
    if (unchanged(state, command)) return null
    return blocked(state, command, content) ?: price?.let { shortOf(state, command, it) } ?: Refusal.Invalid
}

private fun unchanged(
    state: GameState,
    command: GameCommand,
): Boolean =
    when (command) {
        is SetFightMode, is SetFavoriteDungeon, is UnpinCompanion -> true
        is PinLeader -> command.tool == null || command.tool in state.heroes
        is LockGear -> command.id in state.bag
        is LockBeast -> command.id in state.beasts
        is SetAppearance -> state.heroes[command.tool]?.look != null && command.look in 0..1
        is SetSpending -> command.split == state.split && command.reserve == state.reserve
        is RenameHero -> state.heroes[command.tool]?.name == command.name
        is EquipWorkTool -> state.beasts[command.id]?.let { it.tool == command.tool } == true
        else -> false
    }

private fun missing(
    state: GameState,
    command: GameCommand,
    content: GameContent,
): Boolean =
    when (command) {
        is TrainSkill -> command.tool !in state.heroes
        is RenameHero -> command.tool !in state.heroes
        is Enhance -> state.heroes[command.tool]?.gear?.containsKey(command.slot) != true
        is Equip -> command.tool !in state.heroes || command.id !in state.bag
        is Sell -> command.id !in state.bag
        is Melt -> command.id !in state.bag
        is LockGear -> command.id !in state.bag
        is LockBeast -> command.id !in state.beasts
        is Reforge -> command.id !in state.bag
        is ChooseReforge -> state.bag[command.id]?.reforged == null
        is BuyBack -> state.sold.none { it.gear.id == command.id }
        is BuyGear -> shopOffers(state, command.now, content).none { it.id == command.offer }
        is TrainBeast -> command.id !in state.beasts
        is FeedBeast -> command.id !in state.beasts
        is AssignJob -> command.id !in state.beasts
        is Release -> (command.others + command.keep).any { it !in state.beasts }
        is Combine -> command.ids.any { it !in state.bag }
        is ChooseNature -> state.pets[command.species]?.offeredNature == null
        is BossRematch -> command.boss !in state.slain
        else -> false
    }

private fun blocked(
    state: GameState,
    command: GameCommand,
    content: GameContent,
): Refusal? {
    if (missing(state, command, content)) return Refusal.NotFound
    return when (command) {
        is UpgradeFacility -> {
            val maxed = facilityLevel(state, command.facility) >= MAX_FACILITY
            if (maxed) {
                Refusal.Maxed
            } else {
                Refusal.Locked.takeIf {
                    facilityCost(
                        state,
                        command.facility,
                        content,
                    ) == null
                }
            }
        }

        is InvestProject -> {
            val buildable = Facility.entries.any { facilityCost(state, it, content) != null }
            Refusal.Locked.takeIf { buildable || !beastsOpen(state, content) }
        }

        OfferLighthouse -> {
            Refusal.Locked.takeIf { lighthouseCost(state, content) == null }
        }

        is TrainSkill -> {
            val maxed = state.heroes[command.tool]?.let { skillLevel(it) >= MAX_SKILL } == true
            val closed = facilityLevel(state, Facility.Library) < SKILL_LIBRARY
            if (maxed) Refusal.Maxed else Refusal.Locked.takeIf { closed }
        }

        is CraftItem -> {
            Refusal.Locked.takeIf { !craftOpen(state, command.item) }
        }

        is GetWorkTool -> {
            Refusal.Locked.takeIf { command.craft && facilityLevel(state, Facility.Forge) < 1 }
        }

        is Enhance -> {
            val level = state.heroes[command.tool]?.enhance?.get(command.slot) ?: 0
            val maxed = level >= content.economy.enhance.caps[difficultyOf(state, content)]
            if (maxed) {
                Refusal.Maxed
            } else {
                Refusal.Locked.takeIf {
                    enhanceCost(state, command.tool, command.slot, content) ==
                        null
                }
            }
        }

        is Reforge, is RefineStones -> {
            Refusal.Locked.takeIf { !workshopOpen(state, command) }
        }

        is Combine -> {
            combineRefusal(state, command, content)
        }

        is CombineRunes -> {
            when {
                !workshopOpen(state, command) -> Refusal.Locked
                freeRunes(state, command.rune) < RUNE_INPUTS -> Refusal.Stock
                else -> null
            }
        }

        is Release -> {
            releaseRefusal(state, command)
        }

        is StageResult -> {
            stageRefusal(state, command, content)
        }

        is ThroneResult -> {
            throneRefusal(state, command, content)
        }

        is TowerCleared -> {
            towerRefusal(state, command)
        }

        is Sell -> {
            keptOrWorn(state, command.id)
        }

        is Melt -> {
            keptOrWorn(state, command.id)
        }

        is Equip -> {
            Refusal.InUse
        }

        is BuyGear, Summon, is CraftFromTokens -> {
            Refusal.BagFull.takeIf { bagFull(state) }
        }

        is TrainBeast -> {
            Refusal.Maxed.takeIf { state.beasts[command.id]?.let { trainBeastCost(state, it, content) } == null }
        }

        is FeedBeast -> {
            Refusal.Stock.takeIf { (state.items[Consumable.BeastFeed] ?: 0) <= 0 }
        }

        is SetCompanion -> {
            Refusal.Locked.takeIf { !slotOpen(state, command.slot, content) }
        }

        is RerollTraits -> {
            val slot = state.heroes[command.tool]?.traits?.getOrNull(command.slot)
            if (slot == null) Refusal.NotFound else Refusal.AlreadyDone.takeIf { slot.chosen != null }
        }

        is ChooseTrait, is ChoosePath, is ChangeJob -> {
            Refusal.AlreadyDone
        }

        is DungeonResult -> {
            Refusal.Locked.takeIf { !dungeonsOpen(state) }
        }

        is LabyrinthFinished -> {
            if (!labyrinthOpen(state)) Refusal.Locked else Refusal.Charges
        }

        else -> {
            null
        }
    }
}

/** 팔거나 분해할 수 없는 장비의 까닭. */
private fun keptOrWorn(
    state: GameState,
    id: Int,
): Refusal {
    val gear = state.bag[id]
    return when {
        gear?.locked == true -> Refusal.Kept
        id in equippedIds(state) -> Refusal.InUse
        else -> Refusal.Mythic
    }
}

private fun combineRefusal(
    state: GameState,
    command: Combine,
    content: GameContent,
): Refusal? {
    val gear = command.ids.mapNotNull { state.bag[it] }
    val count = gear.firstOrNull()?.let { combineRule(it.grade, content) }?.count
    return when {
        !workshopOpen(state, command) -> Refusal.Locked
        count != null && (command.ids.size != count || command.ids.distinct().size != count) -> Refusal.Count
        gear.map { it.grade }.distinct().size > 1 -> Refusal.Mismatch
        gear.any { combineRule(it.grade, content) == null } -> Refusal.Maxed
        gear.any { it.locked } -> Refusal.Kept
        gear.any { it.id in equippedIds(state) } -> Refusal.InUse
        else -> null
    }
}

private fun releaseRefusal(
    state: GameState,
    command: Release,
): Refusal? {
    val keep = state.beasts.getValue(command.keep)
    val others = command.others.map { state.beasts.getValue(it) }
    val distinct = (command.others + command.keep).distinct().size
    return when {
        keep.stars >= MAX_STARS -> Refusal.Maxed
        others.size != RELEASE_COUNT || distinct != RELEASE_COUNT + 1 -> Refusal.Count
        others.any { it.species != keep.species } -> Refusal.Mismatch
        others.any { it.locked } -> Refusal.Kept
        others.any { held(state, it) } -> Refusal.InUse
        else -> null
    }
}

private fun stageRefusal(
    state: GameState,
    command: StageResult,
    content: GameContent,
): Refusal? {
    val stage = command.stage
    return when {
        stage < 1 -> Refusal.NotFound
        stage > state.stage -> Refusal.Locked
        stage in state.cleared -> Refusal.AlreadyDone
        stage % content.economy.stages.region == 0 && state.tickets < 1 -> Refusal.Tickets
        else -> null
    }
}

private fun throneRefusal(
    state: GameState,
    command: ThroneResult,
    content: GameContent,
): Refusal? {
    val per = content.economy.stages.perDifficulty
    val here = state.stage % per == 0 && state.stage in state.cleared
    return when {
        command.gate !in 1..GATES -> Refusal.NotFound
        here && state.stage / per <= state.thrones -> Refusal.AlreadyDone
        !here || command.gate > state.gates + 1 -> Refusal.Locked
        command.gate <= state.gates -> Refusal.AlreadyDone
        else -> null
    }
}

private fun towerRefusal(
    state: GameState,
    command: TowerCleared,
): Refusal? =
    when {
        !towerOpen(state) -> Refusal.Locked
        command.floor < 1 -> Refusal.NotFound
        command.floor <= state.tower -> Refusal.AlreadyDone
        state.tower >= TOP_FLOOR -> Refusal.Maxed
        command.floor > state.tower + 1 -> Refusal.Locked
        else -> null
    }
