package dawn.core.world

import kotlinx.serialization.Serializable

/**
 * 언어와 무관한 이름. [written]은 직접 쓴 땅의 id.
 *
 * 만든 이름은 [Parts]의 순번. 땅은 수식어, 지형, 장소, 보스는 칭호, 사람 이름, 세력은 [first]만. [round]는 거듭 쓴 횟수.
 */
@Serializable
data class NameRef(
    val written: String? = null,
    val first: Int = 0,
    val second: Int = 0,
    val third: Int = 0,
    val round: Int = 0,
)

/** 언어와 무관한 문장. [key]는 번역 키, [names]는 자리마다의 이름. */
@Serializable
data class Line(
    val key: String,
    val names: Map<String, NameRef>,
)

/** 만든 땅의 언어와 무관한 설명. */
@Serializable
data class LandNote(
    val name: NameRef,
    val boss: NameRef,
    val story: List<Line>,
)

private enum class Slot { Land, Boss, Faction }

private val slots =
    mapOf(
        "땅" to Slot.Land,
        "부모땅" to Slot.Land,
        "조상땅" to Slot.Land,
        "보스" to Slot.Boss,
        "중간보스" to Slot.Boss,
        "부모보스" to Slot.Boss,
        "조상보스" to Slot.Boss,
        "세력" to Slot.Faction,
    )

private val koreanOrdinals = listOf("둘째", "셋째", "넷째", "다섯째", "여섯째", "일곱째", "여덟째", "아홉째", "열째")

private val counted = Regex("""(\d+)번째""")

private val mark = Regex("""\{([^{}]*)\}""")

/** 차례를 뗀 이름과 거듭 쓴 횟수. */
private fun unnumbered(text: String): Pair<String, Int> {
    val head = text.substringBefore(' ')
    val rest = text.substringAfter(' ')
    val round = koreanOrdinals.indexOf(head) + 1
    if (round > 0) return rest to round
    val number = counted.matchEntire(head) ?: return text to 0
    return rest to number.groupValues[1].toInt() - 1
}

private fun landRef(
    text: String,
    content: WorldContent,
): NameRef? {
    content.lands.values
        .firstOrNull { it.name == text }
        ?.let { return NameRef(written = it.id) }
    val (name, round) = unnumbered(text)
    val parts = content.parts
    parts.adjectives.forEachIndexed { a, adjective ->
        if (!name.startsWith("$adjective ")) return@forEachIndexed
        val place = name.removePrefix("$adjective ")
        parts.biomes.forEachIndexed { b, biome ->
            val p = biome.places.indexOf(place)
            if (p >= 0) return NameRef(first = a, second = b, third = p, round = round)
        }
    }
    return null
}

private fun bossRef(
    text: String,
    content: WorldContent,
): NameRef? {
    content.lands.values
        .firstOrNull { it.boss == text }
        ?.let { return NameRef(written = it.id) }
    val (name, round) = unnumbered(text)
    val parts = content.parts
    parts.titles.forEachIndexed { t, title ->
        if (!name.startsWith("$title ")) return@forEachIndexed
        val person = parts.names.indexOf(name.removePrefix("$title "))
        if (person >= 0) return NameRef(first = t, second = person, round = round)
    }
    return null
}

private fun factionRef(
    text: String,
    content: WorldContent,
): NameRef? =
    content.parts.factions
        .indexOf(text)
        .takeIf { it >= 0 }
        ?.let { NameRef(first = it) }

/** [template]의 [from]번째 자리표부터 [text]의 [at]에 맞춘 이름. 이름 안의 조사 같은 글자에 속지 않게 끝을 차례로 시험. */
private fun match(
    text: String,
    at: Int,
    template: String,
    from: Int,
    names: Map<String, NameRef>,
    content: WorldContent,
): Map<String, NameRef>? {
    val next = mark.find(template, from)
    val literal = template.substring(from, next?.range?.first ?: template.length)
    if (!text.startsWith(literal, at)) return null
    val start = at + literal.length
    if (next == null) return names.takeIf { start == text.length }
    val key = next.groupValues[1]
    val rest = next.range.last + 1
    if ('/' in key) {
        return key.split('/').firstNotNullOfOrNull { josa ->
            if (text.startsWith(josa, start)) {
                match(text, start + josa.length, template, rest, names, content)
            } else {
                null
            }
        }
    }
    val after = template.substring(rest).substringBefore('{')
    for (end in start + 1..text.length) {
        if (!text.startsWith(after, end)) continue
        val ref = refOf(slots[key], text.substring(start, end), content) ?: continue
        if (names[key].let { it != null && it != ref }) continue
        match(text, end, template, rest, names + (key to ref), content)?.let { return it }
    }
    return null
}

private fun refOf(
    slot: Slot?,
    text: String,
    content: WorldContent,
): NameRef? =
    when (slot) {
        Slot.Land -> landRef(text, content)
        Slot.Boss -> bossRef(text, content)
        Slot.Faction -> factionRef(text, content)
        null -> null
    }

private fun read(
    text: String,
    key: String,
    template: String,
    content: WorldContent,
): Line? = match(text, 0, template, 0, emptyMap(), content)?.let { Line(key, it) }

/** 만든 소문의 한국어 글에서 읽은 문장. 직접 쓴 소문이나 읽을 수 없는 글은 null. */
fun describeHint(
    hint: String,
    content: WorldContent,
): Line? =
    content.parts.hints.firstNotNullOfOrNull { (kind, templates) ->
        templates.indices.firstNotNullOfOrNull { read(hint, "gen.hint.$kind.$it", templates[it], content) }
    }

/** 만든 땅의 저장한 한국어 글에서 읽은 설명. 직접 쓴 땅이나 읽을 수 없는 글은 null. */
fun describeLand(
    land: Land,
    content: WorldContent,
): LandNote? {
    if (land.id in content.lands || land.story.size != 3) return null
    val parts = content.parts
    val event = parts.events.indexOfFirst { it.key == land.event }
    if (event < 0) return null
    val (first, middle, last) = land.story
    val begin = read(first, "gen.event.$event.begin", parts.events[event].begin, content) ?: return null
    val echo =
        parts.echoes.indices.firstNotNullOfOrNull { read(middle, "gen.echo.$it", parts.echoes[it], content) }
            ?: return null
    val end = read(last, "gen.event.$event.end", parts.events[event].end, content) ?: return null
    val name = landRef(land.name, content) ?: return null
    val boss = bossRef(land.boss, content) ?: return null
    return LandNote(name, boss, listOf(begin, echo, end))
}

private val sentenceStart = Regex("""(^|[.!?] )(\p{Ll})""")

private val romans =
    listOf(1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC", 50 to "L", 40 to "XL") +
        listOf(10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")

private fun roman(number: Int): String {
    var left = number
    return buildString {
        for ((value, letters) in romans) {
            while (left >= value) {
                append(letters)
                left -= value
            }
        }
    }
}

/** 번역 키의 글 [words]로 짓는 한 언어의 이름과 문장. 글이 하나라도 없으면 null. */
class LandText(
    private val words: (String) -> String?,
    private val factions: List<String> = emptyList(),
) {
    fun land(ref: NameRef): String? {
        ref.written?.let { return words("land.$it.name") }
        val adjective = words("gen.adjective.${ref.first}") ?: return null
        val place = words("gen.place.${ref.second}.${ref.third}") ?: return null
        return numbered(format("gen.format.land", "adjective" to adjective, "place" to place), ref, "gen.format.again")
    }

    fun boss(ref: NameRef): String? {
        ref.written?.let { return words("land.$it.boss") }
        val title = words("gen.title.${ref.first}") ?: return null
        val name = words("gen.person.${ref.second}") ?: return null
        return numbered(format("gen.format.boss", "title" to title, "name" to name), ref, "gen.format.againBoss")
    }

    /** 문장 안의 땅과 세력에는 언어의 관사를 붙이고, 쉼표로 덧붙인 이름은 뒤에도 쉼표를 둠. */
    fun line(line: Line): String? {
        val template = words(line.key) ?: return null
        val out = StringBuilder()
        var from = 0
        for (match in mark.findAll(template)) {
            val key = match.groupValues[1]
            val ref = line.names[key] ?: continue
            out.append(template, from, match.range.first)
            val value = inSentence(slots[key], ref) ?: return null
            from = match.range.last + 1
            out.append(value)
            if (", " in value && template.getOrNull(from) == ' ') out.append(',')
        }
        out.append(template, from, template.length)
        val filled = fillText(out.toString(), emptyMap())
        return sentenceStart.replace(filled) { it.groupValues[1] + it.groupValues[2].uppercase() }
    }

    private fun inSentence(
        slot: Slot?,
        ref: NameRef,
    ): String? =
        when (slot) {
            Slot.Land -> land(ref)?.let { format("gen.format.inLand", "name" to it) }
            Slot.Boss -> boss(ref)?.let { if (it.startsWith("The ")) it.replaceFirst("The", "the") else it }
            Slot.Faction -> faction(ref)?.let { format("gen.format.inFaction", "name" to it) }
            null -> null
        }

    private fun faction(ref: NameRef): String? = factions.getOrNull(ref.first)?.let { words("term.faction.$it") }

    private fun format(
        key: String,
        vararg values: Pair<String, String>,
    ): String? = words(key)?.let { fillText(it, values.toMap()) }

    private fun numbered(
        name: String?,
        ref: NameRef,
        key: String,
    ): String? {
        if (name == null || ref.round == 0) return name
        val number = ref.round + 1
        val shown = if (words("gen.format.numerals") == "roman") roman(number) else number.toString()
        return format(key, "name" to name, "n" to shown)
    }
}
