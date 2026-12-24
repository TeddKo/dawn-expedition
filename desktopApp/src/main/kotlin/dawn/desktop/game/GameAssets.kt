package dawn.desktop.game

import dawn.core.battle.parseBattleContent
import dawn.core.expedition.ExpeditionContent
import dawn.core.game.GameContent
import dawn.core.game.parseGameContent
import dawn.core.world.parseWorldContent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 고를 것 하나. [picture]는 동작 그림 이름이고 그림이 없으면 빈 글. */
data class Choice(
    val key: String,
    val name: String,
    val detail: String = "",
    val picture: String = "",
)

/** 도감 한 칸의 내용. [names]와 [pictures]는 성장 단계나 전직 순서. */
data class Lore(
    val key: String,
    val names: List<String>,
    val pictures: List<String>,
    val facts: String = "",
    val story: String = "",
    val skills: List<String> = emptyList(),
)

/** 한 언어의 게임 이름과 도감 글. 키는 게임의 식별자. */
data class GameNames(
    val jobs: Map<String, Choice>,
    val traits: Map<String, Choice>,
    val species: Map<String, Choice>,
    val natures: Map<String, Choice>,
    /** 직업마다 전직 갈래 둘의 이름. */
    val classes: Map<String, List<String>>,
    /** 직업마다 전직 갈래 둘의 기술과 상시 효과. */
    val classDetails: Map<String, List<String>>,
    /** 직업마다 1 기본, 2 전직 기술 이름. */
    val jobSkills: Map<String, List<String>>,
    /** 일 이름, 시간대, 날씨, 마을 소식의 글. 키는 데이터의 원문. */
    val terms: Map<String, String>,
    /** 환수의 속성. */
    val elements: Map<String, String>,
    val pets: List<Lore>,
    val beasts: List<Lore>,
    /** 중간 보스, 지역 보스, 벨모어, 던전, 탑의 순서. */
    val bosses: List<Lore>,
    /** 직업마다 기본, 전직 갈래 둘의 순서. 키는 `직업/0`, `직업/1`, `직업/2`. */
    val heroes: List<Lore>,
    /** 직접 쓴 땅의 이름과 이야기. 키는 땅의 식별자. */
    val lands: Map<String, LandLore>,
    /** 직접 쓴 소문. 키는 데이터의 원문. */
    val hints: Map<String, String>,
    /** 번역 키의 글. 만든 땅의 글을 지을 때 사용. 한국어는 저장한 글을 쓰므로 빈 값. */
    val words: Map<String, String> = emptyMap(),
)

/** 직접 쓴 땅 하나의 이름과 이야기. */
data class LandLore(
    val name: String,
    val story: List<String>,
)

/** 한 번만 읽는 게임 콘텐츠와 세 언어의 이름. */
class GameAssets(
    val expedition: ExpeditionContent,
    private val names: Map<String, GameNames>,
) {
    val content: GameContent get() = expedition.game

    /** `ko`, `en`, `ja`의 이름. */
    fun names(code: String): GameNames = names.getValue(code)
}

private fun resource(path: String): String =
    checkNotNull(GameAssets::class.java.getResource(path)) { "콘텐츠 없음: $path" }.readText()

private fun list(json: String) = Json.parseToJsonElement(json).jsonArray.map { it.jsonObject }

private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

private val nameMark = Regex("""\{@(\w+)\}""")

/** [assets]의 콘텐츠. 파일을 읽으므로 화면 스레드 밖에서 호출. */
fun loadGameAssets(): GameAssets {
    val monsters = resource("/monsters/monsters.json")
    val keepers = resource("/keepers/keepers.json")
    val content =
        parseGameContent(
            monsters,
            keepers,
            resource("/economy/economy.json"),
            resource("/beasts/beasts.json"),
            resource("/bosses/bosses.json"),
        )
    val battle =
        parseBattleContent(
            keepers,
            monsters,
            resource("/beasts/beasts.json"),
            resource("/bosses/bosses.json"),
            resource("/bosses/phases.json"),
            resource("/world/boss_skills.json"),
        )
    val world = parseWorldContent(resource("/world/lands.json"), resource("/world/parts.json"))
    val keeperRoot = Json.parseToJsonElement(keepers).jsonObject
    val jobs = keeperRoot.getValue("jobs").jsonArray.map { it.jsonObject }
    val traits = keeperRoot.getValue("traits").jsonArray.map { it.jsonObject }
    val species = list(monsters)
    val names =
        listOf("ko", "en", "ja").associateWith { code ->
            // 한국어는 데이터의 원문, 나머지는 번역 파일.
            val translated =
                if (code == "ko") {
                    null
                } else {
                    Json.parseToJsonElement(resource("/i18n/$code.json")).jsonObject
                }
            val texts = translated?.getValue("text")?.jsonObject
            val shared = translated?.getValue("names")?.jsonObject

            fun said(
                key: String,
                original: String,
            ): String {
                val found = texts?.get(key)?.jsonPrimitive?.content ?: return original
                return nameMark.replace(found) {
                    shared
                        ?.get(it.groupValues[1])
                        ?.jsonPrimitive
                        ?.content
                        .orEmpty()
                }
            }
            val words = texts?.keys?.associateWith { said(it, "") }.orEmpty()
            namesOf(monsters, keepers, content, ::said).copy(words = words)
        }
    return GameAssets(ExpeditionContent(content, battle, world), names)
}

private typealias Said = (key: String, original: String) -> String

private fun JsonObject.objects(key: String) = getValue(key).jsonArray.map { it.jsonObject }

/** `기술 이름: 효과` 줄. [prefix]는 번역 키의 앞부분. */
private fun skillLines(
    skills: List<JsonObject>,
    prefix: String,
    said: Said,
) = skills.mapIndexed { i, skill ->
    val name = said("$prefix.s${i + 1}.name", skill.string("name"))
    "$name: ${said("$prefix.s${i + 1}.effect", skill.string("effect"))}"
}

private fun namesOf(
    monsters: String,
    keepers: String,
    content: GameContent,
    said: Said,
): GameNames {
    val keeperRoot = Json.parseToJsonElement(keepers).jsonObject
    val jobs = keeperRoot.objects("jobs")
    val species = list(monsters)
    val beasts = list(resource("/beasts/beasts.json"))
    val bosses = Json.parseToJsonElement(resource("/bosses/bosses.json")).jsonObject
    val world = Json.parseToJsonElement(resource("/world/lands.json")).jsonObject
    val written = world.objects("lands")
    val hints =
        written.flatMap { land ->
            land.objects("rumors").mapIndexed { i, rumor ->
                rumor.string("hint") to "land.${land.string("id")}.rumor$i"
            }
        } + world.objects("start").map { it.string("hint") to "start.${it.string("land")}" }

    fun term(
        kind: String,
        value: String,
    ) = said("term.$kind.$value", value)

    fun jobName(job: JsonObject) = said("job.${job.string("key")}.name", job.string("name"))

    fun className(
        job: JsonObject,
        path: Int,
    ) = said("job.${job.string("key")}.${"ab"[path]}.name", job.objects("paths")[path].string("name"))
    return GameNames(
        jobs =
            jobs.associate {
                val key = it.string("key")
                key to Choice(key, jobName(it), said("job.$key.intro", it.string("intro")))
            },
        traits =
            keeperRoot.objects("traits").withIndex().associate { (i, trait) ->
                val key = trait.string("name")
                key to Choice(key, said("trait.$i.name", key), said("trait.$i.effect", trait.string("effect")))
            },
        species =
            species.associate {
                val key = it.string("key")
                val facts =
                    listOf(
                        "element",
                        "role",
                        "rarity",
                    ).joinToString(" · ") { kind -> term(kind, it.string(kind)) }
                val first =
                    it
                        .getValue("names")
                        .jsonArray
                        .first()
                        .jsonPrimitive.content
                key to Choice(key, said("pet.$key.name1", first), facts, "$key-1")
            },
        natures =
            keeperRoot.objects("natures").withIndex().associate { (i, nature) ->
                val key = nature.string("name")
                key to Choice(key, said("nature.$i.name", key), said("nature.$i.effect", nature.string("effect")))
            },
        classes = jobs.associate { job -> job.string("key") to List(2) { className(job, it) } },
        classDetails =
            jobs.associate { job ->
                val key = job.string("key")
                key to
                    job.objects("paths").mapIndexed { i, path ->
                        val at = "job.$key.${"ab"[i]}"
                        val skill = path.getValue("skill").jsonObject
                        val name = said("$at.s1.name", skill.string("name"))
                        val effect = said("$at.s1.effect", skill.string("effect"))
                        "$name: $effect · ${said("$at.passive", path.string("passive"))}"
                    }
            },
        jobSkills =
            jobs.associate { job ->
                val key = job.string("key")
                val basic = said("job.$key.s1.name", job.getValue("skill").jsonObject.string("name"))
                val advanced =
                    job.objects("paths").mapIndexed { i, path ->
                        said("job.$key.${"ab"[i]}.s1.name", path.getValue("skill").jsonObject.string("name"))
                    }
                key to listOf(basic) + advanced
            },
        terms =
            buildMap {
                content.economy.jobs.list
                    .forEachIndexed { i, job -> put(job.name, said("work.$i", job.name)) }
                val board = content.economy.jobs
                board.weather.keys.forEach { put(it, term("weather", it)) }
                board.news.keys.forEach { put(it, term("news", it)) }
                listOf("새벽", "낮", "저녁", "밤").forEach { put(it, term("time", it)) }
            },
        elements = species.map { it.string("element") }.distinct().associateWith { term("element", it) },
        pets =
            species.map { pet ->
                val key = pet.string("key")
                Lore(
                    key,
                    pet.getValue("names").jsonArray.mapIndexed { i, name ->
                        said("pet.$key.name${i + 1}", name.jsonPrimitive.content)
                    },
                    List(3) { "$key-${it + 1}" },
                    listOf("element", "role", "rarity").joinToString(" · ") { term(it, pet.string(it)) },
                    said("pet.$key.desc", pet.string("desc")),
                    skillLines(pet.objects("skills"), "pet.$key", said),
                )
            },
        beasts =
            beasts.map { beast ->
                val key = beast.string("key")
                Lore(
                    key,
                    listOf(said("beast.$key.name", beast.string("name"))),
                    listOf(key),
                    listOf(
                        term("region", beast.string("land")),
                        term("element", beast.string("element")),
                        term("role", beast.string("role")),
                    ).joinToString(" · "),
                    said("beast.$key.desc", beast.string("desc")),
                    skillLines(beast.objects("skills"), "beast.$key", said),
                )
            },
        bosses = bossLore(bosses, said),
        heroes =
            jobs.flatMap { job ->
                val key = job.string("key")
                val skill = job.getValue("skill").jsonObject
                val paths = job.objects("paths")
                val base =
                    Lore(
                        "$key/0",
                        listOf(jobName(job)),
                        listOf("$key-f1", "$key-m1"),
                        term("role", job.string("role")),
                        said("job.$key.intro", job.string("intro")),
                        skillLines(listOf(skill), "job.$key", said),
                    )
                listOf(base) +
                    paths.mapIndexed { i, path ->
                        val letter = "ab"[i]
                        Lore(
                            "$key/${i + 1}",
                            listOf(className(job, i)),
                            listOf("$key-f2$letter", "$key-m2$letter"),
                            jobName(job),
                            said("job.$key.$letter.intro", path.string("intro")),
                            skillLines(listOf(path.getValue("skill").jsonObject), "job.$key.$letter", said),
                        )
                    }
            },
        lands =
            written.associate { land ->
                val id = land.string("id")
                val story =
                    land.getValue("story").jsonArray.mapIndexed { i, line ->
                        said("land.$id.story$i", line.jsonPrimitive.content)
                    }
                id to LandLore(said("land.$id.name", land.string("name")), story)
            },
        hints = hints.associate { (hint, key) -> hint to said(key, hint) },
    )
}

private fun bossLore(
    bosses: JsonObject,
    said: Said,
): List<Lore> {
    fun lore(
        boss: JsonObject,
        key: String,
        translation: String,
        skills: List<JsonObject> = boss.objects("skills"),
    ) = Lore(
        key,
        listOf(said("$translation.name", boss.string("name"))),
        listOf(boss.string("art")),
        skills = skillLines(skills, translation, said),
    )
    val regional =
        listOf("mid", "land").flatMap { kind ->
            bosses.objects(kind).mapIndexed { i, boss -> lore(boss, "$kind/$i", "boss.$kind.$i") }
        }
    val belmor = lore(bosses.getValue("belmor").jsonObject, "belmor/0", "boss.belmor", emptyList())
    val rest =
        listOf("dungeon", "tower").flatMap { kind ->
            bosses.objects(kind).mapIndexed { i, boss -> lore(boss, "$kind/$i", "boss.$kind.$i") }
        }
    return regional + belmor + rest
}
