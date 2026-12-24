package dawn.desktop.team

import dawn.core.game.ChangeJob
import dawn.core.game.ChooseNature
import dawn.core.game.ChoosePath
import dawn.core.game.ChooseTrait
import dawn.core.game.CombineRunes
import dawn.core.game.Enhance
import dawn.core.game.GameCommand
import dawn.core.game.RerollTraits
import dawn.core.game.SetCompanion
import dawn.core.game.Slot
import dawn.core.game.SocketRunes
import dawn.core.game.TrainSkill
import dawn.core.game.UnpinCompanion
import dawn.core.game.beastLevel
import dawn.core.game.beastRef
import dawn.core.game.eggCost
import dawn.core.game.heroLevel
import dawn.core.game.petLevel
import dawn.core.game.petStage
import dawn.core.game.quoteOf
import dawn.core.game.skillLevel
import dawn.core.usage.Tool
import dawn.core.usage.healthOf
import dawn.desktop.AppState
import dawn.desktop.game.ActionUi
import dawn.desktop.game.GameView
import dawn.desktop.game.action
import dawn.desktop.game.enhanceAction
import dawn.desktop.game.spritesOf
import dawn.desktop.game.stamped
import dawn.desktop.text.Strings
import dawn.desktop.text.text

private const val DAY_MILLIS = 24 * 60 * 60_000L

/** 여러 값 가운데 하나를 고르는 줄. [commands]는 [options]와 같은 순서이고 null이면 바뀌는 것이 없음. */
data class PickUi(
    val label: String,
    val options: List<String>,
    val selected: Int,
    val commands: List<GameCommand?>,
    val note: String = "",
) {
    /** 선택지마다의 식별자. 명령에서 때를 뺀 값이라 목록이 바뀌어도 같은 선택지는 같은 값. */
    val ids: List<String> get() = commands.map { it?.stamped(0, 0).toString() }

    /** [id]를 골랐을 때 보낼 명령. 지금 값이면 null. */
    fun chosen(id: String): GameCommand? {
        val index = ids.indexOf(id)
        return commands.getOrNull(index).takeIf { index != selected }
    }

    /** 지금 값과 규칙이 받는 선택지만 남긴 것. */
    fun offered(game: GameView): PickUi {
        val kept =
            commands.indices.filter { index ->
                val command = commands[index]
                index == selected || command == null || quoteOf(game.state, command, game.content).refusal == null
            }
        return copy(
            options = kept.map(options::get),
            selected = kept.indexOf(selected),
            commands = kept.map(commands::get),
        )
    }
}

/** 팀 목록의 한 줄. */
data class MemberRow(
    val tool: Tool,
    val title: String,
    val caption: String,
    val picture: String,
)

/** 캐릭터마다 직업, 레벨, 기력, 싸우는지, 원정대장인지를 적은 줄. */
fun memberRows(
    state: AppState,
    game: GameView,
    now: Long,
): List<MemberRow> {
    val text = state.settings.text
    val words = text.game
    val sprites = spritesOf(game.state, game.assets)
    val names = game.assets.names(text.locale.language)
    return Tool.entries.filter { it in game.state.heroes }.map { tool ->
        val hero = game.state.heroes.getValue(tool)
        val resting = game.lineup.none { it.tool == tool }
        val energy =
            healthOf(
                state.settings.assignment.hero,
                tool,
                state.usage?.limits.orEmpty(),
                state.settings.thresholds,
                now,
            )?.let { words.energy(it.leftPercent) }
        val caption =
            listOfNotNull(
                names.jobs.getValue(hero.job).name,
                words.level(heroLevel(game.state, tool, game.content)),
                energy,
                if (resting) words.resting else words.fighting,
                words.captain.takeIf { tool == state.party.leader },
            ).joinToString(" · ")
        MemberRow(tool, hero.name, caption, sprites[tool]?.first.orEmpty())
    }
}

/** 원정대장의 직업 고르기. 하루에 이미 바꿨으면 까닭이 붙음. */
fun jobPick(
    game: GameView,
    tool: Tool,
    text: Strings,
): PickUi {
    val hero = game.state.heroes.getValue(tool)
    val names = game.assets.names(text.locale.language)
    val day = (game.state.collectedAt + game.zoneOffset).floorDiv(DAY_MILLIS)
    val commands =
        game.content.jobs.map { ChangeJob(tool, it, day, game.state.collectedAt).takeIf { c -> c.job != hero.job } }
    val refusal = commands.firstNotNullOfOrNull { it }?.let { quoteOf(game.state, it, game.content).refusal }
    return PickUi(
        text.game.job,
        game.content.jobs.map { names.jobs.getValue(it).name },
        game.content.jobs.indexOf(hero.job),
        commands,
        refusal?.let(text.game::refusal) ?: text.game.jobNote,
    ).offered(game)
}

/** 고른 전직 갈래의 이름과 효과. 고르지 않았으면 null. */
fun chosenPath(
    game: GameView,
    tool: Tool,
    text: Strings,
): String? {
    val hero = game.state.heroes.getValue(tool)
    val path = hero.paths[hero.job]?.chosen ?: return null
    val names = game.assets.names(text.locale.language)
    return "${names.classes.getValue(hero.job)[path]} · ${names.classDetails.getValue(hero.job)[path]}"
}

/** 지금 직업의 전직. 열렸고 고를 수 있는 갈래만. */
fun pathActions(
    game: GameView,
    tool: Tool,
    text: Strings,
): List<ActionUi> {
    val hero = game.state.heroes.getValue(tool)
    val path = hero.paths[hero.job] ?: return emptyList()
    val names = game.assets.names(text.locale.language)
    val classes = names.classes.getValue(hero.job)
    val effects = names.classDetails.getValue(hero.job)
    return (0..1)
        .filter { it != path.chosen }
        .map { game.action(classes[it], text.game.choose, ChoosePath(tool, it), text.game, effects[it]) }
        .filter { it.enabled }
}

/** 특성 자리마다 제목과 고를 것. 고른 특성은 다시 권하지 않음. */
data class TraitUi(
    val title: String,
    val chosen: String,
    val detail: String,
    val actions: List<ActionUi>,
)

fun traitSlots(
    game: GameView,
    tool: Tool,
    text: Strings,
): List<TraitUi> {
    val hero = game.state.heroes.getValue(tool)
    val names = game.assets.names(text.locale.language).traits
    val words = text.game
    return hero.traits.mapIndexed { index, slot ->
        val chosen = slot.chosen?.let(names::getValue)
        val offers =
            slot.candidates.filter { it != slot.chosen }.map {
                val trait = names.getValue(it)
                game.action(trait.name, words.choose, ChooseTrait(tool, index, it), words, trait.detail)
            }
        val actions =
            if (chosen == null) {
                offers + game.action(words.reroll, words.reroll, RerollTraits(tool, index), words)
            } else {
                offers.filter { it.enabled }
            }
        TraitUi(words.traitSlot(index + 1), chosen?.name.orEmpty(), chosen?.detail ?: words.changeTrait, actions)
    }
}

/** 메인 환수에게 온 성격 제안. */
fun natureActions(
    game: GameView,
    tool: Tool,
    text: Strings,
): List<ActionUi> {
    val species =
        game.state.heroes
            .getValue(tool)
            .mainPet
    val pet = game.state.pets[species] ?: return emptyList()
    val offered = pet.offeredNature ?: return emptyList()
    val natures = game.assets.names(text.locale.language).natures
    val words = text.game
    val old = natures.getValue(pet.nature)
    val new = natures.getValue(offered)
    return listOf(
        game.action(words.keepNature(old.name), words.choose, ChooseNature(species, false), words, old.detail),
        game.action(words.newNature(new.name), words.choose, ChooseNature(species, true), words, new.detail),
    )
}

/** 메인 환수의 이름, 설명, 그림. */
data class PetUi(
    val name: String,
    val caption: String,
    val picture: String,
)

fun mainPetOf(
    game: GameView,
    tool: Tool,
    text: Strings,
): PetUi? {
    val pet =
        game.state.pets[
            game.state.heroes
                .getValue(tool)
                .mainPet,
        ] ?: return null
    val names = game.assets.names(text.locale.language)
    val lore = names.pets.first { it.key == pet.species }
    val level = petLevel(game.state, pet, game.content)
    val stage = petStage(level)
    val nature = names.natures.getValue(pet.nature)
    val caption = "${text.game.level(level)} · ${text.game.nature}: ${nature.name}"
    return PetUi(lore.names[stage - 1], caption, lore.pictures[stage - 1])
}

/** 환수의 계열이나 마물 이름표의 이름. */
internal fun allyName(
    game: GameView,
    key: String,
    text: Strings,
): String {
    val names = game.assets.names(text.locale.language)
    game.state.pets[key]?.let { pet ->
        val level = petLevel(game.state, pet, game.content)
        return names.pets.first { it.key == key }.names[petStage(level) - 1]
    }
    val beast =
        game.state.beasts.values
            .firstOrNull { beastRef(it.id) == key } ?: return ""
    val name =
        names.beasts
            .first { it.key == beast.species }
            .names
            .first()
    return "$name ★${beast.stars} ${text.game.level(beastLevel(game.state, beast, game.content))}"
}

/** 동료 자리 둘. 자동, 비워 두기, 메인 환수가 아닌 환수와 마물. */
fun companionPicks(
    game: GameView,
    text: Strings,
): List<PickUi> {
    val mains =
        game.state.heroes.values
            .map { it.mainPet }
            .toSet()
    val keys =
        game.state.pets.keys
            .filter { it !in mains } +
            game.state.beasts.values
                .map { beastRef(it.id) }
    return game.state.companions.indices.map { slot ->
        val current = game.state.companions[slot]
        val selected =
            when {
                slot !in game.state.pinnedSlots -> 0
                current == null -> 1
                else -> keys.indexOf(current) + 2
            }
        val auto = current?.takeIf { slot !in game.state.pinnedSlots }?.let { allyName(game, it, text) }
        val refusal = quoteOf(game.state, SetCompanion(slot, null), game.content).refusal
        PickUi(
            text.game.companionSlot(slot + 1),
            listOf(listOfNotNull(text.game.autoCompanion, auto).joinToString(": "), text.game.emptySlot) +
                keys.map { allyName(game, it, text) },
            selected.coerceAtLeast(0),
            listOf<GameCommand?>(UnpinCompanion(slot), SetCompanion(slot, null)) + keys.map { SetCompanion(slot, it) },
            refusal?.let(text.game::refusal).orEmpty(),
        ).offered(game)
    }
}

/** 장비 한 칸. 착용한 장비가 있으면 강화할 수 있음. */
data class SlotUi(
    val title: String,
    val enhance: ActionUi?,
)

fun slotRows(
    game: GameView,
    tool: Tool,
    text: Strings,
): List<SlotUi> {
    val hero = game.state.heroes.getValue(tool)
    val words = text.game
    return Slot.entries.map { slot ->
        val gear = hero.gear[slot]?.let { game.state.bag[it] }
        if (gear == null) {
            SlotUi(words.slot(slot), null)
        } else {
            val level = hero.enhance[slot] ?: 0
            val title = "${words.slot(slot)} · ${words.grade(gear.grade)} ${words.enhanced(level)}"
            SlotUi(title, game.enhanceAction(title, Enhance(tool, slot), words))
        }
    }
}

/** 낀 룬은 빼기, 남은 룬은 끼우기와 합성. */
fun runeActions(
    game: GameView,
    tool: Tool,
    text: Strings,
): List<ActionUi> {
    val words = text.game
    val hero = game.state.heroes.getValue(tool)
    val used =
        game.state.heroes.values
            .flatMap { it.runes }
            .groupingBy { it }
            .eachCount()
    val socketed =
        hero.runes.indices.map { index ->
            val rune = hero.runes[index]
            val left = hero.runes.filterIndexed { i, _ -> i != index }
            val title = "${words.rune(rune.kind)} ${words.level(rune.level)}"
            game.action(title, words.removeRune, SocketRunes(tool, left), words)
        }
    val spare =
        game.state.runes.groupingBy { it }.eachCount().flatMap { (rune, owned) ->
            val free = owned - (used[rune] ?: 0)
            val title = "${words.rune(rune.kind)} ${words.level(rune.level)} · ${words.owned(free)}"
            if (free <= 0) {
                emptyList()
            } else {
                listOfNotNull(
                    game.action(title, words.addRune, SocketRunes(tool, hero.runes + rune), words),
                    game.action(title, words.combineRunes, CombineRunes(rune), words).takeIf { free >= 3 },
                )
            }
        }
    return socketed + spare
}

/** 지금 직업의 기술 이름과 수련. */
fun skillLines(
    game: GameView,
    tool: Tool,
    text: Strings,
): List<String> {
    val hero = game.state.heroes.getValue(tool)
    val names =
        game.assets
            .names(text.locale.language)
            .jobSkills
            .getValue(hero.job)
    return listOfNotNull(names[0], hero.paths[hero.job]?.chosen?.let { names[it + 1] })
}

fun skillAction(
    game: GameView,
    tool: Tool,
    text: Strings,
): ActionUi {
    val level = skillLevel(game.state.heroes.getValue(tool))
    val words = text.game
    return game.action(words.skillLevel(level), words.trainSkill, TrainSkill(tool), words)
}

/** 다음 알까지 모은 별빛. */
fun eggLine(
    game: GameView,
    tool: Tool,
    text: Strings,
): String {
    val hero = game.state.heroes.getValue(tool)
    return text.game.nextEgg(hero.starlight, eggCost(hero))
}
