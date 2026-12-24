package dawn.core.world

/** 마물, 시설 단계, 탑 층의 끝. */
const val MAX_SPECIES = 48
const val MAX_FACILITY_LEVELS = 80
const val MAX_TOWER_FLOORS = 100

/** 남겨 두는 소문의 수. */
const val MAX_RUMORS = 6

private const val MAX_GENERATED_CLEAR_RUMORS = 3
private const val LANDS_KEPT = 24
private const val LEGENDS_KEPT = 50

private val generatedCounts =
    mapOf(
        TriggerKind.SpeciesCaught to 3..6,
        TriggerKind.FacilityLevels to 2..5,
        TriggerKind.TowerFloors to 5..10,
        TriggerKind.BossRematches to 2..4,
        TriggerKind.DaysTogether to 5..10,
    )

/** 쉬움을 끝냈을 때의 첫 세계. */
fun startWorld(
    seed: Long,
    content: WorldContent,
    progress: WorldProgress,
): WorldState =
    WorldState(
        seed = seed,
        rumors =
            content.start.mapIndexed { i, it -> rumor(null, i, it, progress) },
    )

/**
 * 끝낸 땅의 소문을 만들고, 열린 땅이 없으면 가장 먼저 채운 소문의 땅을 여는 함수.
 *
 * 이미 지나간 소문에 새 땅이 생기면 그 소문을 되살리고, 열 땅이 사라진 시작 소문은 버림.
 * 같은 입력에는 멱등. [autoOpen]이 false면 땅은 [openRumor]로만 열림.
 */
fun advanceWorld(
    state: WorldState,
    progress: WorldProgress,
    content: WorldContent,
    stage: Int,
    autoOpen: Boolean = true,
): WorldState {
    val ended = state.lands.filter { !it.closed && it.id in progress.clearedLands }
    val returned = returningRumors(state, progress, content)
    val all = state.rumors + ended.flatMap { rumorsAfter(state.seed, it, progress, content) } + returned
    val rumors = all.filterNot { it.from == null && it.unopenedLand(state, content) == null }
    val ready = state.ready.filter { id -> rumors.any { it.id == id } }
    val met = rumors.filter { it.id !in ready && it.isMet(progress) }.map { it.id }
    val next =
        state.copy(
            lands = state.lands.map { if (it in ended) it.copy(closed = true) else it },
            rumors = rumors,
            ready = ready + met,
            legends = state.legends - returned.map { it.hint }.toSet(),
        )
    val first = next.ready.firstOrNull()
    return forget(
        trim(
            if (first == null ||
                !autoOpen
            ) {
                next
            } else {
                openRumor(next, first, content, stage)
            },
            content,
        ),
        content,
    )
}

/** 직접 쓴 땅, 열린 땅, 소문이 가리키는 땅과 최근 [LANDS_KEPT]곳만 남기고 전설은 최근 [LEGENDS_KEPT]개. */
private fun forget(
    state: WorldState,
    content: WorldContent,
): WorldState {
    val named = state.rumors.mapNotNull { it.from }.toSet()
    val recent = state.lands.takeLast(LANDS_KEPT).toSet()
    val lands = state.lands.filter { it in recent || !it.closed || it.id in named || it.id in content.lands }
    val legends = state.legends.takeLast(LEGENDS_KEPT)
    val hints = state.rumors.map { it.hint } + legends
    return state.copy(
        lands = lands.map { it.described(content) },
        lines =
            hints
                .mapNotNull { hint ->
                    (state.lines[hint] ?: describeHint(hint, content))?.let { hint to it }
                }.toMap(),
        legends = legends,
        dropped = state.dropped + state.lands.size - lands.size,
    )
}

/** 조건을 채워 기다리는 소문 하나로 땅을 여는 함수. 열린 땅이 있거나 조건 미달이면 그대로. */
fun openRumor(
    state: WorldState,
    rumorId: String,
    content: WorldContent,
    stage: Int,
): WorldState {
    if (rumorId !in state.ready || state.lands.any { !it.closed }) return state
    val rumor = state.rumors.firstOrNull { it.id == rumorId } ?: return state
    val written = rumor.unopenedLand(state, content)
    if (written == null && rumor.from == null) return state
    val land =
        if (written == null) {
            generateLand(state, rumor, content, stage)
        } else {
            writtenLand(state, rumor, written, content, stage)
        }
    return state.copy(
        lands = state.lands + land.described(content),
        rumors = state.rumors - rumor,
        ready = state.ready - rumorId,
    )
}

/** 설명이 없는 만든 땅(새로 만들었거나 예전 저장)에 설명을 채운 땅. */
private fun Land.described(content: WorldContent): Land =
    if (note == null) copy(note = describeLand(this, content)) else this

private fun writtenLand(
    state: WorldState,
    rumor: Rumor,
    written: WrittenLand,
    content: WorldContent,
    stage: Int,
) = Land(
    id = written.id,
    parent = rumor.from,
    depth = (state.lands.firstOrNull { it.id == rumor.from }?.depth ?: 0) + 1,
    name = written.name,
    biome = written.biome,
    scene =
        content.parts.biomes
            .first { it.name == written.biome }
            .scene,
    faction = written.faction,
    midBoss = written.mid,
    boss = written.boss,
    story = written.story,
    stage = stage,
)

private fun rumor(
    from: String?,
    index: Int,
    written: WrittenRumor,
    progress: WorldProgress,
) = Rumor(
    id = "${from ?: "start"}-$index",
    from = from,
    hint = written.hint,
    trigger = written.trigger,
    baseline = progress.value(written.trigger.kind, from),
)

private fun Rumor.unopenedLand(
    state: WorldState,
    content: WorldContent,
): WrittenLand? {
    val rumors = if (from == null) content.start else content.lands[from]?.rumors
    val land = content.lands[rumors?.getOrNull(id.substringAfterLast('-').toInt())?.land]
    return land?.takeIf { written -> state.lands.none { it.id == written.id } }
}

private fun returningRumors(
    state: WorldState,
    progress: WorldProgress,
    content: WorldContent,
): List<Rumor> {
    val closed = state.lands.filter { it.closed }.mapNotNull { content.lands[it.id] }
    val sources = listOf(null to content.start) + closed.map { it.id to it.rumors }
    val current = state.rumors.map { it.id }.toSet()
    return sources
        .flatMap { (from, written) -> written.mapIndexed { i, it -> rumor(from, i, it, progress) } }
        .filter { it.id !in current && it.unopenedLand(state, content) != null }
}

private fun rumorsAfter(
    seed: Long,
    land: Land,
    progress: WorldProgress,
    content: WorldContent,
): List<Rumor> {
    val written = content.lands[land.id]?.rumors ?: generatedRumors(seed, land, progress, content.parts)
    return written.mapIndexed { i, it -> rumor(land.id, i, it, progress) }
}

private fun generatedRumors(
    seed: Long,
    land: Land,
    progress: WorldProgress,
    parts: Parts,
): List<WrittenRumor> {
    val random = WorldRandom(seed, "${land.id}-rumors")
    val others =
        generatedCounts
            .map { (kind, counts) -> Trigger(kind, random.range(counts)) }
            .filter { it.count <= limitOf(it.kind) - progress.value(it.kind, land.id) }
            .toMutableList()
    val triggers = mutableListOf(Trigger(TriggerKind.LandCleared))
    repeat(1 + random.below(2)) {
        if (others.isNotEmpty()) triggers += others.removeAt(random.below(others.size))
    }
    val values = mapOf("땅" to land.name, "보스" to land.boss, "세력" to land.faction)
    return triggers.map { WrittenRumor(fillText(random.pick(parts.hints.getValue(it.kind)), values), it) }
}

private fun WorldProgress.value(
    kind: TriggerKind,
    from: String?,
): Int =
    when (kind) {
        TriggerKind.LandCleared -> 0
        TriggerKind.SpeciesCaught -> species
        TriggerKind.FacilityLevels -> facilityLevels
        TriggerKind.TowerFloors -> towerFloors
        TriggerKind.BossRematches -> rematches[from] ?: 0
        TriggerKind.DaysTogether -> days
    }

private fun limitOf(kind: TriggerKind): Int =
    when (kind) {
        TriggerKind.SpeciesCaught -> MAX_SPECIES
        TriggerKind.FacilityLevels -> MAX_FACILITY_LEVELS
        TriggerKind.TowerFloors -> MAX_TOWER_FLOORS
        TriggerKind.LandCleared, TriggerKind.BossRematches, TriggerKind.DaysTogether -> Int.MAX_VALUE
    }

private fun Rumor.isMet(progress: WorldProgress): Boolean =
    if (trigger.kind == TriggerKind.LandCleared) {
        from in progress.clearedLands
    } else {
        progress.value(trigger.kind, from) - baseline >= minOf(trigger.count, limitOf(trigger.kind) - baseline)
    }

/** 여섯을 넘는 만큼만 전설로 이동. 직접 쓴 땅이 남은 소문과 가장 새 "땅을 끝냄" 소문은 보존. */
private fun trim(
    state: WorldState,
    content: WorldContent,
): WorldState {
    val over = state.rumors.size - MAX_RUMORS
    if (over <= 0) return state
    val (clears, others) =
        state.rumors
            .filter { it.unopenedLand(state, content) == null }
            .partition { it.trigger.kind == TriggerKind.LandCleared }
    val old = clears.dropLast(MAX_GENERATED_CLEAR_RUMORS)
    val dropped = (old + others + clears.drop(old.size).dropLast(1)).take(over).toSet()
    val ids = dropped.map { it.id }.toSet()
    return state.copy(
        rumors = state.rumors.filterNot { it in dropped },
        ready = state.ready.filterNot { it in ids },
        legends = state.legends + state.rumors.filter { it in dropped }.map { it.hint },
    )
}
