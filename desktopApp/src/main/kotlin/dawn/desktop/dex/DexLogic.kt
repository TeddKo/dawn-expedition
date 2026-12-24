package dawn.desktop.dex

import dawn.core.game.Dungeon
import dawn.core.game.petLevel
import dawn.core.game.petStage
import dawn.desktop.game.GameView
import dawn.desktop.game.Lore
import dawn.desktop.text.Strings

enum class DexKind { Pets, Beasts, Bosses, Heroes }

private const val TOWER_STEP = 10
private const val UNKNOWN = "???"

/** 도감의 그림 칸. 모르는 것은 이름 없이 윤곽만. */
data class DexCell(
    val key: String,
    val name: String,
    val picture: String,
    val known: Boolean,
)

/** 자세한 화면의 그림 하나와 이름. */
data class DexForm(
    val name: String,
    val picture: String,
    val known: Boolean,
)

data class DexDetail(
    val title: String,
    val facts: String,
    val story: String,
    val skills: List<String>,
    val forms: List<DexForm>,
)

private fun lores(
    game: GameView,
    kind: DexKind,
    text: Strings,
): List<Lore> {
    val names = game.assets.names(text.locale.language)
    return when (kind) {
        DexKind.Pets -> names.pets
        DexKind.Beasts -> names.beasts
        DexKind.Bosses -> names.bosses
        DexKind.Heroes -> names.heroes
    }
}

/** 아는 그림의 수. 0이면 아직 만나지 못함. */
private fun knownForms(
    game: GameView,
    kind: DexKind,
    lore: Lore,
): Int {
    val state = game.state
    val all = lore.pictures.size
    return when (kind) {
        DexKind.Pets -> {
            state.pets[lore.key]?.let { petStage(petLevel(state, it, game.content)) } ?: 0
        }

        DexKind.Beasts -> {
            if (lore.key in state.dex || state.beasts.values.any { it.species == lore.key }) all else 0
        }

        DexKind.Bosses -> {
            val (group, index) = lore.key.split("/").let { it[0] to it[1].toInt() }
            val beaten =
                when (group) {
                    "mid" -> game.content.midBosses[index] in state.slain
                    "land" -> game.content.landBosses[index] in state.slain
                    "belmor" -> state.thrones > 0
                    "dungeon" -> Dungeon.entries[index] in state.dungeons
                    else -> state.tower >= (index + 1) * TOWER_STEP
                }
            if (beaten) all else 0
        }

        DexKind.Heroes -> {
            val job = lore.key.substringBefore('/')
            val path = lore.key.substringAfter('/').toInt()
            val known =
                state.heroes.values.any {
                    if (path == 0) {
                        it.job == job || job in it.skills || job in it.paths
                    } else {
                        it.paths[job]?.chosen == path - 1
                    }
                }
            if (known) all else 0
        }
    }
}

fun dexCells(
    game: GameView,
    kind: DexKind,
    text: Strings,
): List<DexCell> =
    lores(game, kind, text).map { lore ->
        val known = knownForms(game, kind, lore)
        val form = (known - 1).coerceIn(0, lore.pictures.lastIndex)
        // 영웅의 그림은 성장이 아니라 여성과 남성 모습.
        val shown = if (kind == DexKind.Heroes) 0 else form
        val name = lore.names.getOrElse(shown) { lore.names.first() }
        DexCell(lore.key, if (known > 0) name else UNKNOWN, lore.pictures[shown], known > 0)
    }

fun dexDetail(
    game: GameView,
    kind: DexKind,
    key: String,
    text: Strings,
): DexDetail? {
    val lore = lores(game, kind, text).firstOrNull { it.key == key } ?: return null
    val known = knownForms(game, kind, lore)
    if (known == 0) return null
    val forms =
        lore.pictures.mapIndexed { i, picture ->
            val label =
                if (kind == DexKind.Heroes) {
                    text.genders[i]
                } else {
                    lore.names.getOrElse(i) { lore.names.first() }
                }
            DexForm(if (i < known) label else UNKNOWN, picture, i < known)
        }
    val title = dexCells(game, kind, text).first { it.key == key }.name
    val skills = if (kind == DexKind.Pets) lore.skills.take(known) else lore.skills
    return DexDetail(title, lore.facts, lore.story, skills, forms)
}
