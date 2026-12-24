package dawn.desktop.statusbar

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toPixelMap
import dawn.core.SPRITE_SIZE
import dawn.core.game.Dungeon
import dawn.core.game.Front
import dawn.core.statusbar.Activity
import dawn.core.statusbar.sceneOf
import dawn.core.world.LandText
import dawn.desktop.text.EnStrings
import dawn.desktop.text.JaStrings
import dawn.desktop.text.Strings
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

private const val TOWER_ZONE = 10
private const val LAND_MID = 10
private const val LAND_BOSS = 20

private fun resource(path: String): String? =
    SceneWords::class.java.getResourceAsStream(path)?.use { it.readBytes().decodeToString() }

private fun jsonOf(path: String) = Json.parseToJsonElement(checkNotNull(resource(path)) { "자료 없음: $path" }).jsonObject

/** 새 땅의 지형별로 있는 배경에 덧입히는 색. */
internal val tints by lazy {
    jsonOf("/scenes/tints.json").mapValues { (_, hex) ->
        ColorFilter.tint(
            Color(
                hex.jsonPrimitive.content
                    .removePrefix("#")
                    .toLong(16),
            ),
            BlendMode.SrcAtop,
        )
    }
}

/** 전투 기록의 배경 이름. 싸운 곳을 따름. */
internal fun sceneOfReel(
    picture: StatusBarPicture,
    reel: Reel,
): String {
    val value = reel.value.coerceAtLeast(1)
    return when (reel.front) {
        Front.Stage -> {
            sceneOf(if (reel.boss) Activity.BossFight else picture.activity, value, picture.rest)
        }

        Front.Boss -> {
            sceneOf(Activity.BossFight, value, picture.rest)
        }

        Front.Tower -> {
            "tower-${(value - 1) / TOWER_ZONE + 1}"
        }

        Front.Dungeon -> {
            "dungeon-" +
                Dungeon.entries
                    .getOrElse(reel.value) { Dungeon.Gold }
                    .name
                    .lowercase()
        }

        Front.Labyrinth -> {
            "maze"
        }

        Front.Throne -> {
            "throne-$value"
        }

        Front.Abyss -> {
            "abyss"
        }

        Front.Land -> {
            val part =
                when {
                    value == LAND_BOSS -> "boss"
                    value == LAND_MID -> "mid"
                    value < LAND_MID -> "road"
                    else -> "deep"
                }
            reel.land?.let { "${it.scene}-$part" } ?: sceneOf(picture.activity, picture.stage, picture.rest)
        }
    }
}

/** 새 땅의 배경에 덧입히는 색. 다른 곳은 null. */
internal fun tintOfReel(
    picture: StatusBarPicture,
    reel: Reel,
): ColorFilter? = reel.land?.takeIf { reel.front == Front.Land }?.let { tints[it.biome] }

/** 싸우는 곳과 하는 일의 낱말. */
private class SceneWords(
    val code: String,
    val bossFight: String,
    val battle: String,
    val tower: (Int) -> String,
    val dungeons: List<String>,
    val labyrinth: String,
    val throne: (Int) -> String,
    val abyss: (Int) -> String,
    val step: (String, Int) -> String,
)

private val koWords =
    SceneWords(
        "ko",
        "보스전",
        "전투",
        { "별의 탑 ${it}층" },
        listOf("황금 광산", "잊힌 대장간", "고대 서고"),
        "심연의 미궁",
        { "밤의 왕좌 ${it}관문" },
        { "심연 ${it}층" },
        { land, step -> "$land ${step}번째 칸" },
    )

private val enWords =
    SceneWords(
        "en",
        "boss fight",
        "fighting",
        { "Star Tower, floor $it" },
        listOf("Gold Mine", "Forgotten Forge", "Ancient Archive"),
        "Abyssal Labyrinth",
        { "Throne of Night, gate $it" },
        { "Abyss, depth $it" },
        { land, step -> "$land, step $step" },
    )

private val jaWords =
    SceneWords(
        "ja",
        "ボス戦",
        "戦闘",
        { "星の塔${it}階" },
        listOf("黄金の鉱山", "忘れられた鍛冶場", "古代の書庫"),
        "深淵の迷宮",
        { "夜の玉座 第${it}関門" },
        { "深淵${it}階" },
        { land, step -> "$land ${step}マス目" },
    )

private val landTexts = ConcurrentHashMap<String, JsonObject>()

/** [code] 언어의 새 땅 글. 언어마다 한 번만 읽음. */
internal fun landTextsOf(code: String): JsonObject =
    landTexts.getOrPut(code) { jsonOf("/i18n/$code.json")["text"]?.jsonObject ?: JsonObject(emptyMap()) }

/** 직접 쓴 땅은 번역한 이름, 만든 땅은 설명에서 지은 이름. 한국어는 저장한 이름이 곧 원문. */
private fun landName(
    reel: Reel,
    words: SceneWords,
): String {
    val land = reel.land ?: return words.battle
    if (words.code == "ko") return land.name
    val texts = landTextsOf(words.code)

    fun said(key: String) = texts[key]?.jsonPrimitive?.content
    return said("land.${land.id}.name")
        ?: land.note?.let { LandText(::said).land(it.name) }
        ?: words.battle
}

/** 전투 기록을 보이는 장면의 설명. */
internal fun reelCaption(
    text: Strings,
    reel: Reel,
    activity: Activity,
): String {
    val words =
        when (text) {
            EnStrings -> enWords
            JaStrings -> jaWords
            else -> koWords
        }
    val value = reel.value
    val onMarch = reel.front == Front.Stage || reel.front == Front.Boss
    val region = regionOf(value)
    val place =
        when (reel.front) {
            Front.Stage, Front.Boss -> {
                val scene = sceneOf(if (reel.boss) Activity.BossFight else activity, value)
                when {
                    scene.endsWith("-boss") -> text.bossRoom(region)
                    scene.endsWith("-mid") -> text.midway(region)
                    scene.endsWith("-deep") -> text.deepIn(region)
                    else -> text.regionPath(region)
                }
            }

            Front.Tower -> {
                words.tower(value)
            }

            Front.Dungeon -> {
                words.dungeons.getOrElse(value) { words.dungeons.first() }
            }

            Front.Labyrinth -> {
                words.labyrinth
            }

            Front.Throne -> {
                words.throne(value)
            }

            Front.Abyss -> {
                words.abyss(value)
            }

            Front.Land -> {
                words.step(landName(reel, words), value)
            }
        }
    val doing =
        when {
            reel.boss && onMarch -> text.sceneDoing(Activity.BossFight, text.bossName(region, isMid(value)))
            reel.boss -> words.bossFight
            onMarch && activity != Activity.BossFight -> text.sceneDoing(activity, "")
            else -> words.battle
        }
    return text.scene(place, doing)
}

private val rows = ConcurrentHashMap<String, IntRange>()

/** 눈 감은 칸에서 몸이 있는 첫 줄과 끝 줄. */
internal fun opaqueRows(sprite: String): IntRange =
    rows.getOrPut(sprite) {
        val pixels =
            spriteOf(sprite).toPixelMap(EYES_CLOSED_FRAME * SPRITE_SIZE, 0, SPRITE_SIZE, SPRITE_SIZE)
        val filled =
            (0 until SPRITE_SIZE).filter { y -> (0 until SPRITE_SIZE).any { x -> pixels[x, y].alpha > 0f } }
        filled.first()..filled.last()
    }

/** 이불 위로 몸의 3분의 2가 보이는 그림의 위쪽 좌표. 머리는 그림 위로 나가지 않고, 낮게 있어도 되면 [lowest]. */
internal fun bedTop(
    sprite: String,
    blanket: Int,
    lowest: Int,
): Int {
    val body = opaqueRows(sprite)
    val height = body.last - body.first + 1
    return minOf(lowest, maxOf(-body.first, blanket - body.first - ceil(height * 2 / 3f).toInt()))
}
