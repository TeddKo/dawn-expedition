package dawn.desktop.quest

import dawn.desktop.game.GameView
import dawn.desktop.game.spritesOf
import dawn.desktop.statusbar.bossArtNamed
import dawn.desktop.statusbar.bossArtOf
import dawn.desktop.text.Blocker
import dawn.desktop.text.Strings

private const val TOP_FLOOR = 100
private const val ZONE = 10
private const val STRIP = 6
private const val STRIP_BEFORE = 2
private const val THRONE_GATES = 3

/** 목록의 작은 그림. [source]는 동작 그림 이름이거나 `item:부위`. [dim]은 아직 닿지 못한 것. */
data class IconArt(
    val source: String,
    val dim: Boolean = false,
)

/** 화면 위의 배너. [guardians]는 배경 앞에 세우는 그림, [biome]은 새 땅의 배경에 덧입힐 지형. */
data class BannerArt(
    val scene: String,
    val guardians: List<String>,
    val dim: Boolean = false,
    val biome: String? = null,
)

/** 지금 층 둘레의 탑. [current]는 [floors]에서 지금 층의 자리이고 오른 층이 없으면 -1. */
data class TowerStrip(
    val floors: List<Int>,
    val cleared: List<Boolean>,
    val current: Int,
    val icons: List<IconArt?>,
    val nextRelic: Int?,
)

/** `land-forest`의 `forest`처럼 [region]번째 땅의 배경 이름. */
private fun sceneName(region: Int) = bossArtOf(region, mid = false).substringAfter('-')

private fun zoneOf(floor: Int) = (floor - 1) / ZONE + 1

/** 이야기 보스의 그림. 모르는 이름이면 첫 중간 보스. */
internal fun bossSprite(
    game: GameView,
    boss: String,
): String {
    val index = (game.content.midBosses + game.content.landBosses).indexOf(boss)
    val known = game.assets.names("ko").bosses
    return known.getOrNull(index)?.pictures?.first() ?: bossArtNamed(boss) ?: bossArtOf(0, mid = true)
}

private fun latestSlain(game: GameView): String? {
    val story = game.content.midBosses + game.content.landBosses
    return game.state.slain
        .maxByOrNull { story.indexOf(it) }
        ?.let { bossSprite(game, it) }
}

private fun leaderSprites(game: GameView): List<String> =
    spritesOf(game.state, game.assets)[
        game.state.leader ?: game.state.heroes.keys
            .firstOrNull(),
    ]?.toList().orEmpty()

private fun throneLocked(game: GameView): Boolean =
    game.state.thrones == 0 && game.state.gates == 0 && blockerOf(game) != Blocker.Throne

private fun openWorldLand(game: GameView) =
    game.state.world
        ?.lands
        ?.firstOrNull { !it.closed && it.id !in game.state.clearedLands }

private fun landsBanner(game: GameView): BannerArt {
    val land = openWorldLand(game)
    if (land == null) {
        return BannerArt("wide-night-road", listOf("bell-steppe-boss"), dim = game.state.world == null)
    }
    val guardian = bossArtNamed(land.boss) ?: "land-${land.scene}"
    return BannerArt("wide-${land.scene}-boss", listOf(guardian), biome = land.biome)
}

/** 화면 위에 둘 배너. 미궁은 끝 방에 나오는 던전 보스 가운데 하나를 세움. 배너가 없는 화면은 null. */
fun pageBanner(
    page: QuestPage,
    game: GameView,
): BannerArt? =
    when (page) {
        QuestPage.Tower -> {
            val zone = zoneOf(minOf(game.state.tower + 1, TOP_FLOOR))
            BannerArt("wide-tower-$zone", listOf("tower-${zone * ZONE}"), towerLocked(game))
        }

        QuestPage.Dungeons -> {
            val name = "dungeon-${game.state.favorite.name.lowercase()}"
            BannerArt("wide-$name", listOf(name), dungeonsLocked(game))
        }

        QuestPage.Labyrinth -> {
            BannerArt("wide-maze", listOf("dungeon-forge"), labyrinthLocked(game))
        }

        QuestPage.Throne -> {
            val gate = (game.state.gates + 1).coerceIn(1, THRONE_GATES)
            BannerArt("wide-throne-$gate", listOf("belmor"), throneLocked(game))
        }

        QuestPage.Abyss -> {
            val guardian = bossArtOf(LANDS - 1, mid = false)
            BannerArt("wide-abyss", listOf(guardian), game.state.thrones < ABYSS_THRONES)
        }

        QuestPage.Lands -> {
            landsBanner(game)
        }

        QuestPage.Records -> {
            BannerArt("wide-camp", leaderSprites(game))
        }

        QuestPage.Rematches -> {
            val latest = latestSlain(game)
            val art = latest ?: bossArtOf(0, mid = true)
            val place = if (art.startsWith("mid-")) "mid" else "boss"
            val scene = art.substringAfter('-').takeIf { art.startsWith("mid-") || art.startsWith("land-") }
            BannerArt("wide-${scene ?: sceneName(0)}-$place", listOf(art), latest == null)
        }

        QuestPage.LastFight, QuestPage.Dex -> {
            null
        }
    }

/** 원정 화면의 배너. 지금 땅과 그 땅의 보스. */
fun expeditionBanner(game: GameView): BannerArt {
    val land = questMap(game).land
    return BannerArt("wide-${sceneName(land)}-boss", listOf(bossArtOf(land, mid = false)))
}

/** 지도의 여섯 땅 그림. 아직 닿지 못한 땅은 흐림. */
fun mapIcons(game: GameView): List<IconArt> {
    val map = questMap(game)
    return map.cleared.mapIndexed { land, done ->
        IconArt(bossArtOf(land, mid = false), dim = !done && land > map.land)
    }
}

fun towerStrip(game: GameView): TowerStrip {
    val tower = game.state.tower
    val nextRelic = ((tower / ZONE + 1) * ZONE).takeIf { it <= TOP_FLOOR }
    val start = (tower - STRIP_BEFORE).coerceIn(1, TOP_FLOOR - STRIP + 1)
    val floors = MutableList(STRIP) { start + it }
    if (nextRelic != null && nextRelic !in floors) floors[STRIP - 1] = nextRelic
    return TowerStrip(
        floors,
        floors.map { it <= tower },
        floors.indexOf(tower),
        floors.map { floor ->
            IconArt("tower-$floor", dim = floor > tower && floor != nextRelic).takeIf { floor % ZONE == 0 }
        },
        nextRelic,
    )
}

/** 모험 목록 한 줄의 그림. 배너에 서는 첫 그림이고 도감은 원정대장의 메인 환수. */
fun adventureIcon(
    page: QuestPage,
    game: GameView,
): IconArt {
    if (page == QuestPage.Dex) return IconArt(leaderSprites(game).lastOrNull() ?: bossArtOf(0, mid = true))
    val banner = pageBanner(page, game)
    return IconArt(banner?.guardians?.firstOrNull() ?: bossArtOf(0, mid = true), banner?.dim == true)
}

/** 원정 화면의 보스 다시 잡기 줄의 그림. */
fun rematchIcon(game: GameView): IconArt {
    val latest = latestSlain(game)
    return IconArt(latest ?: bossArtOf(0, mid = true), latest == null)
}

/** 원정 화면의 마지막 전투 줄의 그림인 원정대장. 치른 전투가 없으면 흐림. */
fun fightIcon(game: GameView): IconArt =
    IconArt(leaderSprites(game).firstOrNull() ?: bossArtOf(0, mid = true), game.state.march.replay == null)

/** 배너를 읽어 주는 글. 곳, 수호자, 잠김. */
fun bannerLabel(
    game: GameView,
    place: String,
    banner: BannerArt,
    text: Strings,
): String {
    val bosses = game.assets.names(text.locale.language).bosses
    val guardians =
        banner.guardians.mapNotNull { art -> bosses.firstOrNull { art in it.pictures }?.names?.first() }
    return (listOf(place) + guardians + listOfNotNull(text.quest.locked.takeIf { banner.dim })).joinToString(" · ")
}
