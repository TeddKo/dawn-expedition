package dawn.core.world

private val ordinals = listOf("", "둘째 ", "셋째 ", "넷째 ", "다섯째 ", "여섯째 ", "일곱째 ", "여덟째 ", "아홉째 ", "열째 ")

private fun ordinal(round: Int): String = ordinals.getOrNull(round) ?: "${round + 1}번째 "

/**
 * [index]번째 이름. 조합을 [key]마다 정해진 순서로 섞어 차례로 쓰고 다 쓰면 차례를 붙임.
 *
 * 순번으로만 정하므로 기록에서 뺀 땅의 이름도 다시 나오지 않음.
 */
private fun nameAt(
    seed: Long,
    key: String,
    firsts: List<String>,
    seconds: List<String>,
    written: Set<String>,
    index: Int,
): String {
    val combos = firsts.flatMap { first -> seconds.map { "$first $it" } }.filterNot { it in written }.toMutableList()
    val random = WorldRandom(seed, "names:$key")
    for (i in combos.lastIndex downTo 1) {
        val j = random.below(i + 1)
        combos[i] = combos[j].also { combos[j] = combos[i] }
    }
    return ordinal(index / combos.size) + combos[index % combos.size]
}

/** 직접 쓴 땅이 없는 소문에서 조합한 땅. */
internal fun generateLand(
    state: WorldState,
    rumor: Rumor,
    content: WorldContent,
    stage: Int,
): Land {
    val parts = content.parts
    val random = WorldRandom(state.seed, rumor.id)
    val byId = state.lands.associateBy { it.id }
    val parent = byId.getValue(requireNotNull(rumor.from))
    val previous = state.lands.last()
    val ancestors = generateSequence(parent.parent?.let(byId::get)) { land -> land.parent?.let(byId::get) }.toList()
    val ancestor = if (ancestors.isEmpty()) parent else random.pick(ancestors)

    val biome = random.pick(parts.biomes.filter { it.name != parent.biome && it.name != previous.biome })
    val event = random.pick(parts.events.filter { it.key != parent.event && it.key != previous.event })
    val faction =
        if (random.below(2) == 0) parent.faction else random.pick(parts.factions.filter { it != parent.faction })

    val written = content.lands.values
    val number = state.dropped + state.lands.size
    val names = written.map { it.name }.toSet()
    val bosses = written.flatMap { listOf(it.boss, it.mid) }.toSet()
    val name = nameAt(state.seed, biome.name, parts.adjectives, biome.places, names, number)
    val boss = nameAt(state.seed, "boss", parts.titles, parts.names, bosses, number * 2)
    val midBoss = nameAt(state.seed, "boss", parts.titles, parts.names, bosses, number * 2 + 1)

    val values =
        mapOf(
            "땅" to name,
            "부모땅" to parent.name,
            "조상땅" to ancestor.name,
            "보스" to boss,
            "중간보스" to midBoss,
            "부모보스" to parent.boss,
            "조상보스" to ancestor.boss,
            "세력" to faction,
        )
    return Land(
        id = "land-${number + 1}",
        parent = parent.id,
        depth = parent.depth + 1,
        name = name,
        biome = biome.name,
        scene = biome.scene,
        faction = faction,
        midBoss = midBoss,
        boss = boss,
        story = listOf(event.begin, random.pick(parts.echoes), event.end).map { fillText(it, values) },
        stage = stage,
        event = event.key,
    )
}
