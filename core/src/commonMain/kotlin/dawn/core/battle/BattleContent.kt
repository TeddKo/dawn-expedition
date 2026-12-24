package dawn.core.battle

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class SkillData(
    val name: String,
    val effect: String,
    val cooldown: Int = 0,
    val telegraph: Boolean = false,
    val below: Int = 0,
    val borrowable: Boolean = false,
)

@Serializable
private data class PathData(
    val name: String,
    val skill: SkillData,
    val passive: String,
)

@Serializable
private data class JobData(
    val key: String,
    val role: String,
    val effect: String,
    val skill: SkillData,
    val paths: List<PathData>,
)

@Serializable
private data class NamedEffect(
    val name: String,
    val effect: String,
)

@Serializable
private data class KeepersFile(
    val jobs: List<JobData>,
    val traits: List<NamedEffect>,
    val natures: List<NamedEffect>,
)

@Serializable
private data class PhasesFile(
    val mid: List<BossData>,
    val elite: List<SkillData>,
)

@Serializable
private data class BiomeData(
    val words: List<String>,
)

@Serializable
private data class TemplateData(
    val noun: String,
    val effect: String,
    val telegraph: Boolean = false,
)

@Serializable
private data class TemplatesData(
    val normal: List<TemplateData>,
    val big: List<TemplateData>,
    val phase: List<TemplateData>,
)

@Serializable
private data class LandSkillsFile(
    val biomes: Map<String, BiomeData>,
    val templates: TemplatesData,
)

@Serializable
private data class CreatureData(
    val key: String,
    val element: String,
    val role: String,
    val skills: List<SkillData>,
    val land: String = "",
    val grade: String = "",
)

@Serializable
private data class BossData(
    val name: String,
    val skills: List<SkillData>,
    val art: String = "",
)

@Serializable
private data class GatesData(
    val art: String,
    val gates: List<BossData>,
)

@Serializable
private data class WrittenData(
    val mid: BossData,
    val boss: BossData,
)

@Serializable
private data class BossesFile(
    val mid: List<BossData>,
    val land: List<BossData>,
    val belmor: GatesData,
    val dungeon: List<BossData>,
    val tower: List<BossData>,
    val written: List<WrittenData>,
)

/** 직업의 한 갈래. */
data class PathKit(
    val name: String,
    val skill: Skill,
    val passive: Passive,
)

/** 직업 하나. */
data class JobKit(
    val role: Role,
    val effect: Passive,
    val skill: Skill,
    val paths: List<PathKit>,
)

/** 환수 계열이나 마물 종. 환수의 스킬은 단계 순서. */
data class Creature(
    val key: String,
    val element: Element,
    val role: Role,
    val skills: List<Skill>,
    val land: String = "",
    val elite: Boolean = false,
)

/** 보스 하나. [art]는 그림 이름, [phase]는 보통부터 더해지는 중간보스의 국면. */
data class BossKit(
    val name: String,
    val skills: List<Skill>,
    val borrowable: List<Skill>,
    val phase: List<Skill> = emptyList(),
    val art: String = "",
)

/** 만든 땅 보스의 기술 틀. 지형 앞말은 이름에 붙임. */
data class LandTemplates(
    val words: Map<String, List<String>>,
    val normal: List<Skill>,
    val big: List<Skill>,
    val phase: List<Skill>,
)

/** 전투가 읽는 콘텐츠. 지역 보스와 중간보스는 지역 순서, 탑 수호자는 층 순서. */
data class BattleContent(
    val jobs: Map<String, JobKit>,
    val pets: Map<String, Creature>,
    val beasts: Map<String, Creature>,
    val midBosses: List<BossKit>,
    val landBosses: List<BossKit>,
    val gates: List<BossKit>,
    val dungeonBosses: List<BossKit>,
    val guardians: List<BossKit>,
    val writtenBosses: Map<String, BossKit>,
    val traits: Map<String, Trait>,
    val natures: Map<String, Trait>,
    val eliteTraits: List<Skill>,
    val landTemplates: LandTemplates,
)

private val elements =
    mapOf(
        "숲" to Element.Forest,
        "수정" to Element.Crystal,
        "번개" to Element.Thunder,
        "바람" to Element.Wind,
        "불꽃" to Element.Flame,
    )

private val roles =
    mapOf(
        "수호" to Role.Guard,
        "방어" to Role.Guard,
        "공격" to Role.Attack,
        "마법" to Role.Attack,
        "지원" to Role.Attack,
        "치유" to Role.Healer,
    )

private val json = Json { ignoreUnknownKeys = true }

private fun skillOf(
    data: SkillData,
    cost: Int,
    foe: Boolean = false,
) = parseSkill(data.name, data.effect, cost, data.cooldown, data.telegraph, data.below, foe)

private fun creature(data: CreatureData) =
    Creature(
        data.key,
        elements.getValue(data.element),
        roles.getValue(data.role),
        data.skills.map { skillOf(it, BattleTuning.PET_COST) },
        data.land,
        data.grade == "정예",
    )

private fun bossOf(
    data: BossData,
    art: String = data.art,
): BossKit {
    val skills = data.skills.map { skillOf(it, 0, foe = true) }
    val borrowable = skills.filterIndexed { i, _ -> data.skills[i].borrowable }
    return BossKit(data.name, skills, borrowable, art = art)
}

/**
 * `keepers.json`, `monsters.json`, `beasts.json`, `bosses.json`, `phases.json`, `boss_skills.json`의 내용을 읽은 값.
 *
 * 모르는 효과면 예외.
 */
fun parseBattleContent(
    keepersJson: String,
    monstersJson: String,
    beastsJson: String,
    bossesJson: String,
    phasesJson: String,
    landSkillsJson: String,
): BattleContent {
    val keepers = json.decodeFromString<KeepersFile>(keepersJson)
    val jobs =
        keepers.jobs.associate { job ->
            val paths =
                job.paths.map { PathKit(it.name, skillOf(it.skill, BattleTuning.PATH_COST), parsePassive(it.passive)) }
            val kit =
                JobKit(
                    roles.getValue(job.role),
                    parsePassive(job.effect),
                    skillOf(job.skill, BattleTuning.BASIC_COST),
                    paths,
                )
            job.key to kit
        }
    val bosses = json.decodeFromString<BossesFile>(bossesJson)
    val phases = json.decodeFromString<PhasesFile>(phasesJson)
    val phaseOf = phases.mid.associate { it.name to bossOf(it).skills }
    val lands = json.decodeFromString<LandSkillsFile>(landSkillsJson)

    fun templates(list: List<TemplateData>) =
        list.map { parseSkill(it.noun, it.effect, telegraph = it.telegraph, foe = true) }

    fun traitsOf(list: List<NamedEffect>) = list.associate { it.name to parseTrait(it.effect) }
    return BattleContent(
        jobs = jobs,
        pets = json.decodeFromString<List<CreatureData>>(monstersJson).associate { it.key to creature(it) },
        beasts = json.decodeFromString<List<CreatureData>>(beastsJson).associate { it.key to creature(it) },
        midBosses = bosses.mid.map { bossOf(it).copy(phase = phaseOf.getValue(it.name)) },
        landBosses = bosses.land.map { bossOf(it) },
        gates = bosses.belmor.gates.map { bossOf(it, bosses.belmor.art) },
        dungeonBosses = bosses.dungeon.map { bossOf(it) },
        guardians = bosses.tower.map { bossOf(it) },
        writtenBosses = bosses.written.flatMap { listOf(it.mid, it.boss) }.associate { it.name to bossOf(it) },
        traits = traitsOf(keepers.traits),
        natures = traitsOf(keepers.natures),
        eliteTraits = phases.elite.map { skillOf(it, 0, foe = true) },
        landTemplates =
            LandTemplates(
                lands.biomes.mapValues { it.value.words },
                templates(lands.templates.normal),
                templates(lands.templates.big),
                templates(lands.templates.phase).map { it.copy(below = BattleTuning.PHASE_BELOW) },
            ),
    )
}

/** 역할별 기본 능력치. 성장 배율을 곱하기 전의 값. */
fun baseStats(role: Role): Stats =
    when (role) {
        Role.Guard -> Stats(1300, 80)
        Role.Attack -> Stats(900, 110)
        Role.Healer -> Stats(1000, 90)
    }

private fun defaultRow(role: Role) = if (role == Role.Guard) Row.Front else Row.Back

/** 원정대장이나 원정대원. [path]는 0이 전직 전, 1과 2가 전직 갈래. */
fun BattleContent.heroUnit(
    job: String,
    path: Int,
    id: String,
): BattleUnit {
    val kit = jobs.getValue(job)
    val advanced = kit.paths.getOrNull(path - 1)
    return BattleUnit(
        id = id,
        side = Side.Ally,
        row = if (kit.effect.kind == PassiveKind.BackAttack) Row.Back else defaultRow(kit.role),
        kind = UnitKind.Hero,
        role = kit.role,
        element = Element.Forest,
        stats = baseStats(kit.role),
        skills = listOfNotNull(advanced?.skill, kit.skill),
        passives = listOfNotNull(kit.effect, advanced?.passive),
    )
}

/** 환수. [stage]는 1~3이고 [breakthrough] 한 단계마다 공격과 체력 5%. */
fun BattleContent.petUnit(
    key: String,
    stage: Int,
    id: String,
    breakthrough: Int = 0,
): BattleUnit {
    val pet = pets.getValue(key)
    return BattleUnit(
        id = id,
        side = Side.Ally,
        row = defaultRow(pet.role),
        kind = UnitKind.Pet,
        role = pet.role,
        element = pet.element,
        stats = baseStats(pet.role),
        skills = listOf(pet.skills[stage - 1]),
        breakthrough = breakthrough,
    ).scaled(100 + breakthrough * 5L)
}

/** 포획한 마물. */
fun BattleContent.beastUnit(
    key: String,
    id: String,
): BattleUnit {
    val beast = beasts.getValue(key)
    return BattleUnit(
        id = id,
        side = Side.Ally,
        row = defaultRow(beast.role),
        kind = UnitKind.Monster,
        role = beast.role,
        element = beast.element,
        stats = baseStats(beast.role),
        skills = beast.skills.asReversed(),
        art = key,
    )
}
