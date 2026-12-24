package dawn.desktop.game

import dawn.core.expedition.Usage
import dawn.core.game.Beast
import dawn.core.game.Consumable
import dawn.core.game.Facility
import dawn.core.game.Gear
import dawn.core.game.Gender
import dawn.core.game.Grade
import dawn.core.game.Material
import dawn.core.game.Modifier
import dawn.core.game.Option
import dawn.core.game.Pet
import dawn.core.game.Rune
import dawn.core.game.RuneKind
import dawn.core.game.Slot
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.settings.AppSettings
import dawn.desktop.text.Language
import dawn.desktop.usage.UsageSnapshot

const val VIEW_NOW = 1_800_000_000_000L

val viewAssets by lazy { loadGameAssets() }

private fun hired(tool: Tool): NewHero {
    val names = viewAssets.names("ko")
    return NewHero(tool, if (tool == Tool.Claude) "새벽" else "노을", Gender.Female, 0, "swordsman", "", "")
}

/** 원정대장만 막 만든 상태. */
fun emptyGame(): GameView {
    val usage = usageOf()
    val state = dawn.core.game.GameState(seed = 7)
    val scope = GameScope(viewAssets, state)
    val hire = hiresOf(state, viewAssets, usage, emptySet(), "ko").first()
    val hero = hired(hire.tool).copy(trait = hire.traits.first().key, egg = hire.eggs.first().key)
    check(scope.hire(hero, Feed(Usage(emptyList()), emptySet()), VIEW_NOW, 0))
    return GameView(scope.state.copy(collectedAt = VIEW_NOW), viewAssets)
}

fun usageOf() =
    UsageSnapshot(emptyList(), emptyMap(), emptyList(), 0, mapOf(Tool.Claude to VIEW_NOW), emptyMap(), emptySet())

fun gear(
    id: Int,
    slot: Slot,
    grade: Grade,
    locked: Boolean = false,
) = Gear(
    id,
    slot,
    grade,
    0,
    100.0,
    List(grade.ordinal.coerceAtMost(3)) {
        Option(Modifier.entries[it], 5 + it)
    },
    locked = locked,
)

/** 장비와 마물이 조금 있는 상태. */
fun earlyGame(): GameView {
    val base = emptyGame()
    val content = viewAssets.content
    val beast = content.beasts.first()
    val state = base.state
    val hero = state.heroes.getValue(Tool.Claude)
    return base.copy(
        state =
            state.copy(
                stage = 12,
                gold = 50_000.0,
                shards = 120,
                stones = 9,
                heroes = mapOf(Tool.Claude to hero.copy(xp = 2_000.0, gear = mapOf(Slot.Weapon to 1))),
                bag =
                    listOf(
                        gear(1, Slot.Weapon, Grade.Rare),
                        gear(2, Slot.Helm, Grade.Common),
                        gear(3, Slot.Helm, Grade.Common),
                        gear(4, Slot.Boots, Grade.Common),
                        gear(5, Slot.Ring, Grade.Epic, locked = true),
                    ).associateBy { it.id },
                nextId = 100,
                beasts = mapOf(10 to Beast(10, beast.key, 2), 11 to Beast(11, content.beasts[1].key, 4)),
                materials = mapOf(Material.Ore to 30.0, Material.Leather to 4.0),
                items = mapOf(Consumable.WoodCharm to 3, Consumable.HealthPotion to 2),
                facilities = mapOf(Facility.Mine to 1),
                books = 2.0,
            ),
    )
}

/** 끝까지 진행한 상태. */
fun lateGame(): GameView {
    val base = earlyGame()
    val content = viewAssets.content
    val state = base.state
    val hero = state.heroes.getValue(Tool.Claude)
    val pets =
        content.species.take(30).associate {
            it.key to Pet(it.key, content.natures[0], female = true, shiny = false, xpTenths = 40_000_000)
        } + state.pets.mapValues { it.value.copy(xpTenths = 40_000_000, offeredNature = content.natures[1]) }
    val bag = (1..90).map { gear(it, Slot.entries[it % 8], Grade.entries[it % 5], locked = it % 7 == 0) }
    val second =
        hero.copy(
            name = "노을",
            job = "mage",
            mainPet = content.species[1].key,
            gear = emptyMap(),
            runes = emptyList(),
        )
    return base.copy(
        state =
            state.copy(
                stage = 470,
                gold = 987_654_321.0,
                shards = 4_200,
                stones = 900,
                training = 800,
                pets = pets,
                heroes =
                    mapOf(
                        Tool.Claude to
                            hero.copy(
                                xp = 3_000_000.0,
                                job = "archer",
                                gear = Slot.entries.associateWith { slot -> bag.last { it.slot == slot }.id },
                                enhance = mapOf(Slot.Weapon to 12),
                                runes = listOf(Rune(RuneKind.MultiShot, 2)),
                            ),
                        Tool.Codex to second,
                    ),
                bag = bag.associateBy { it.id },
                runes = listOf(Rune(RuneKind.MultiShot, 2)) + List(3) { Rune(RuneKind.HealShield) },
                beasts =
                    content.beasts.take(40).withIndex().associate { (i, it) ->
                        100 + i to
                            Beast(100 + i, it.key, 1 + i % 5, locked = i == 0)
                    },
                facilities = Facility.entries.associateWith { 8 },
                items = Consumable.entries.associateWith { 7 },
                materials = Material.entries.associateWith { 120.0 },
                slain = (content.midBosses + content.landBosses).toSet(),
                thrones = 1,
                tower = 100,
                dungeons =
                    dawn.core.game.Dungeon.entries
                        .toSet(),
                dex =
                    content.beasts
                        .take(44)
                        .map { it.key }
                        .toSet(),
                projects = 2,
            ),
    )
}

fun appState(
    game: GameView?,
    language: Language = Language.Korean,
) = AppState(
    AppSettings(language = language),
    usageOf(),
    ActorStatus(null, false),
    ActorStatus(null, false),
    ActivityState(Activity.Hunting, 0),
    game = game,
    refreshedAt = VIEW_NOW,
)
