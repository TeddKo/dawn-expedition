package dawn.core.world

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val LANDS = 520

private val content =
    parseWorldContent(
        File("../assets/world/lands.json").readText(),
        File("../assets/world/parts.json").readText(),
    )

private val hangul = Regex("[ㄱ-ㆎ가-힣]")

private fun json(language: String) =
    Json.parseToJsonElement(File("../assets/i18n/$language.json").readText()).jsonObject

private fun words(language: String): (String) -> String? {
    val file = json(language)
    val names = file.getValue("names").jsonObject
    val texts =
        file.getValue("text").jsonObject.mapValues { (_, value) ->
            Regex("""\{@(\w+)\}""").replace(value.jsonPrimitive.content) {
                names.getValue(it.groupValues[1]).jsonPrimitive.content
            }
        }
    return texts::get
}

/** 한국어는 데이터의 원문이 곧 번역. */
private fun koreanWords(): (String) -> String? {
    val parts = content.parts
    val texts = json("ko").mapValues { it.value.jsonPrimitive.content }.toMutableMap()
    parts.adjectives.forEachIndexed { i, it -> texts["gen.adjective.$i"] = it }
    parts.titles.forEachIndexed { i, it -> texts["gen.title.$i"] = it }
    parts.names.forEachIndexed { i, it -> texts["gen.person.$i"] = it }
    parts.biomes.forEachIndexed { b, biome ->
        biome.places.forEachIndexed { p, it -> texts["gen.place.$b.$p"] = it }
    }
    parts.factions.forEach { texts["term.faction.$it"] = it }
    parts.events.forEachIndexed { i, it ->
        texts["gen.event.$i.begin"] = it.begin
        texts["gen.event.$i.end"] = it.end
    }
    parts.echoes.forEachIndexed { i, it -> texts["gen.echo.$i"] = it }
    parts.hints.forEach { (kind, group) -> group.forEachIndexed { i, it -> texts["gen.hint.$kind.$i"] = it } }
    content.lands.values.forEach {
        texts["land.${it.id}.name"] = it.name
        texts["land.${it.id}.boss"] = it.boss
    }
    return texts::get
}

private class History(
    val lands: List<Land>,
    val lines: Map<String, Line>,
    val state: WorldState,
)

private fun history(seed: Long): History {
    var progress = WorldProgress()
    var state = startWorld(seed, content, progress)
    val lands = linkedMapOf<String, Land>()
    val lines = linkedMapOf<String, Line>()
    var step = 0
    while (lands.size < LANDS) {
        step++
        progress =
            progress.copy(
                clearedLands = state.lands.map { it.id }.toSet(),
                species = minOf(step, MAX_SPECIES),
                facilityLevels = minOf(step, MAX_FACILITY_LEVELS),
                towerFloors = minOf(step * 2, MAX_TOWER_FLOORS),
                rematches = state.lands.associate { it.id to step },
                days = step,
            )
        state = advanceWorld(state, progress, content, 1)
        state.lands.forEach { lands.getOrPut(it.id) { it } }
        lines.putAll(state.lines)
    }
    return History(lands.values.toList(), lines, state)
}

class LandTextTest {
    private val made = history(1)
    private val generated = made.lands.filter { it.id !in content.lands }

    private fun hints() = made.state.rumors.map { it.hint } + made.state.legends

    @Test
    fun `만든 땅과 소문과 전설에는 모두 설명이 있다`() {
        assertTrue(generated.size >= 500, "generated ${generated.size}")
        assertEquals(emptyList(), generated.filter { it.note == null }.take(3))
        val written =
            (content.start + content.lands.values.flatMap { it.rumors }).map { it.hint }.toSet()
        assertEquals(emptyList(), hints().filter { it !in written && it !in made.state.lines })
        assertTrue(
            made.state.lines.keys
                .all { it in hints() },
        )
    }

    @Test
    fun `설명에서 지은 한국어는 저장한 글과 같다`() {
        val text = LandText(koreanWords(), content.parts.factions)
        for (land in generated) {
            val note = assertNotNull(land.note)
            if (note.name.round == 0) assertEquals(land.name, text.land(note.name))
            if (note.boss.round == 0) assertEquals(land.boss, text.boss(note.boss))
            val refs = note.story.flatMap { it.names.values }
            if (refs.all { it.round == 0 }) assertEquals(land.story, note.story.map { text.line(it) })
        }
        for ((hint, line) in made.lines) {
            if (line.names.values.all { it.round == 0 }) assertEquals(hint, text.line(line))
        }
    }

    @Test
    fun `영어와 일본어는 빠진 글도 한글도 남은 자리표도 겹치는 이름도 없다`() {
        for (language in listOf("en", "ja")) {
            val text = LandText(words(language), content.parts.factions)
            val names = generated.map { assertNotNull(text.land(assertNotNull(it.note).name)) }
            val bosses =
                generated.flatMap { land ->
                    val note = assertNotNull(land.note)
                    val mid = note.story.firstNotNullOfOrNull { it.names["중간보스"] }
                    listOfNotNull(text.boss(note.boss), mid?.let { assertNotNull(text.boss(it)) })
                }
            val lines = generated.flatMap { assertNotNull(it.note).story } + made.lines.values
            val sentences = lines.map { assertNotNull(text.line(it), it.key) }
            for (shown in names + bosses + sentences) {
                assertTrue(
                    shown.isNotBlank() && !hangul.containsMatchIn(shown) && '{' !in shown && "  " !in shown &&
                        "the the " !in shown.lowercase(),
                    "$language: $shown",
                )
            }
            val written = content.lands.keys.map { assertNotNull(words(language)("land.$it.name")) }
            assertEquals(names.size + written.size, (names + written).toSet().size, language)
            val mids = generated.count { land -> land.note?.story?.any { "중간보스" in it.names } == true }
            assertEquals(generated.size + mids, bosses.toSet().size, language)
        }
    }

    @Test
    fun `설명이 없는 예전 저장의 땅과 소문은 다음 진행에서 같은 설명을 얻는다`() {
        var progress = WorldProgress()
        var state = startWorld(3, content, progress)
        repeat(40) {
            progress =
                progress.copy(clearedLands = state.lands.map { land -> land.id }.toSet(), days = it * 100, species = 48)
            state = advanceWorld(state, progress, content, 1)
        }
        val old = state.copy(lands = state.lands.map { it.copy(note = null) }, lines = emptyMap())
        val saved = Json.encodeToString(WorldState.serializer(), old)
        assertTrue("note" !in saved && "lines" !in saved)
        val loaded = Json.decodeFromString(WorldState.serializer(), saved)
        assertEquals(state, advanceWorld(loaded, progress, content, 1))
    }

    @Test
    fun `영어 문장은 관사와 첫 대문자를 갖춤`() {
        val text = LandText(words("en"), content.parts.factions)
        val opening = Line("gen.hint.FacilityLevels.0", mapOf("세력" to NameRef()))
        assertTrue(assertNotNull(text.line(opening)).startsWith("The "))
        val king = Line("gen.hint.LandCleared.1", mapOf("보스" to NameRef(written = "root-city")))
        assertEquals("Words left by the King Who Buried His Name spread through the village", text.line(king))
    }
}
