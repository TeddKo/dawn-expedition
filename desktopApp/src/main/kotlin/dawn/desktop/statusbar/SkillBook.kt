package dawn.desktop.statusbar

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 캐릭터 하나의 기본 공격과 기술. */
internal data class SkillSet(
    val basic: SkillFx,
    val skill: SkillFx,
)

@Serializable
private class Skill(
    val fx: SkillFx,
    val name: String = "",
    val telegraph: Boolean = false,
    val below: Int? = null,
)

@Serializable
private class Path(
    val skill: Skill,
)

@Serializable
private class Job(
    val key: String,
    val basic: SkillFx,
    val skill: Skill,
    val paths: List<Path>,
)

@Serializable
private class Jobs(
    val jobs: List<Job>,
)

@Serializable
private class Creature(
    val key: String,
    val name: String = "",
    val land: String = "",
    val skills: List<Skill>,
)

@Serializable
private class Boss(
    val name: String,
    val art: String,
    val land: String,
    val skills: List<Skill>,
)

@Serializable
private class Gate(
    val skills: List<Skill>,
)

@Serializable
private class Belmor(
    val name: String,
    val art: String,
    val gates: List<Gate>,
)

@Serializable
private class Named(
    val name: String,
    val art: String,
    val skills: List<Skill>,
)

@Serializable
private class Written(
    val mid: Named,
    val boss: Named,
)

@Serializable
private class Bosses(
    val land: List<Boss>,
    val mid: List<Boss>,
    val belmor: Belmor,
    val dungeon: List<Named>,
    val tower: List<Named>,
    val written: List<Written>,
)

@OptIn(ExperimentalSerializationApi::class)
private val data =
    Json {
        ignoreUnknownKeys = true
        decodeEnumsCaseInsensitive = true
    }

private inline fun <reified T> asset(path: String): T {
    val stream = checkNotNull(SkillSet::class.java.getResourceAsStream(path)) { "자료 없음: $path" }
    return data.decodeFromString(stream.use { it.readBytes().decodeToString() })
}

private val jobs by lazy { asset<Jobs>("/keepers/keepers.json").jobs.associateBy { it.key } }
private val pets by lazy { asset<List<Creature>>("/monsters/monsters.json").associateBy { it.key } }
private val beasts by lazy { asset<List<Creature>>("/beasts/beasts.json").associateBy { it.key } }

private val bossData by lazy { asset<Bosses>("/bosses/bosses.json") }
private val bosses by lazy { (bossData.mid + bossData.land).associateBy { it.art } }
private val landBeasts by lazy {
    bossData.land.map { boss ->
        beasts.values.filter { it.land == boss.land }.map { it.key }
    }
}

/** 땅과 중간 보스 밖의 보스. */
private val otherBosses by lazy {
    bossData.dungeon + bossData.tower + bossData.written.flatMap { listOf(it.mid, it.boss) }
}

private val bossArts by lazy {
    (bossData.mid + bossData.land).associate { it.name to it.art } +
        otherBosses.associate { it.name to it.art } +
        (bossData.belmor.name to bossData.belmor.art)
}

private val bossSprites by lazy { bossArts.values.toSet() }

private val namedFx by lazy {
    val skills =
        jobs.values.flatMap { job -> listOf(job.skill) + job.paths.map { it.skill } } +
            (pets.values + beasts.values).flatMap { it.skills } +
            (bossData.mid + bossData.land).flatMap { it.skills } +
            otherBosses.flatMap { it.skills } +
            bossData.belmor.gates.flatMap { it.skills }
    skills.filter { it.name.isNotEmpty() }.associate { it.name to it.fx }
}

/** 이름이 [name]인 기술의 효과. 자료에 없으면 null. */
internal fun skillFxNamed(name: String): SkillFx? = namedFx[name]

/** 이름이 [name]인 보스의 그림. 자료에 없으면 null. */
internal fun bossArtNamed(name: String): String? = bossArts[name]

internal val jobKeys get() = jobs.keys
internal val petKeys get() = pets.keys
internal val beastKeys get() = beasts.keys

/** `region`번째 땅의 마물 그림 이름. */
internal fun beastsOf(region: Int): List<String> = landBeasts[region]

/** `region`번째 땅의 중간 보스나 땅 보스 그림 이름. */
internal fun bossArtOf(
    region: Int,
    mid: Boolean,
): String = (if (mid) bossData.mid else bossData.land)[region].art

/** 마물과 보스의 이름. 그 밖의 그림은 null. */
internal fun enemyNameOf(sprite: String): String? = bosses[sprite]?.name ?: beasts[sprite]?.name

/** 환수나 포획한 마물의 그림인지 여부. 환수는 이름 끝이 단계 숫자. */
internal fun isMonster(sprite: String) = sprite in beasts || sprite.substringAfter('-').toIntOrNull() != null

/** 그림 이름에 해당하는 자료 경로. */
internal fun spritePath(sprite: String): String {
    val folder =
        when {
            sprite in beasts -> "beasts"
            sprite in bossSprites -> "bosses"
            isMonster(sprite) -> "monsters"
            else -> "keepers"
        }
    return "/$folder/$sprite.png"
}

/** 자료에 없는 그림의 기술. */
internal val wildSkills =
    SkillFx(FxShape.Slash, FxTone.Blood, detail = FxDetail.Sparks).let { SkillSet(it, it.copy(size = 2)) }

internal val bossWarning = SkillFx(FxShape.Mark, FxTone.Blood, size = 2)

/** 환수와 마물은 기본 공격 자료가 없어 기술과 같은 색의 작은 베기를 씀. */
private fun creatureSkills(skill: SkillFx) = SkillSet(SkillFx(FxShape.Slash, skill.tone, detail = skill.detail), skill)

/**
 * 그림 이름으로 찾는 기술.
 *
 * 원정대장은 `직업-m2a`처럼 단계와 갈래, 환수는 `계열-단계`, 마물은 이름만.
 */
internal fun skillsOf(sprite: String): SkillSet {
    val name = sprite.substringBefore('-')
    val form = sprite.substringAfter('-', "")
    jobs[name]?.let { job ->
        val path = job.paths.getOrNull("ab".indexOf(form.lastOrNull() ?: ' '))
        return SkillSet(job.basic, (path?.skill ?: job.skill).fx)
    }
    pets[name]?.let { pet ->
        val stage = (form.toIntOrNull() ?: 1).coerceIn(1, pet.skills.size)
        return creatureSkills(pet.skills[stage - 1].fx)
    }
    return beasts[name]?.let { creatureSkills(it.skills.first().fx) } ?: wildSkills
}

/** 그림이 `art`인 보스의 평소 공격과, 예고한 뒤에 쓰는 필살기. */
internal fun bossSkillsOf(art: String): SkillSet {
    val skills = bosses.getValue(art).skills
    return SkillSet(
        skills.first { !it.telegraph && it.below == null }.fx,
        skills.first { it.telegraph }.fx,
    )
}

/** 적에게 다가가 치는 모양인지 여부. 나머지는 제자리에서 씀. */
internal val SkillFx.melee: Boolean
    get() = shape == FxShape.Slash || shape == FxShape.Thrust || shape == FxShape.Quake

/** 적이 아니라 쓴 쪽에 나타나는 모양인지 여부. */
internal val SkillFx.supportive: Boolean
    get() = shape == FxShape.Shield || shape == FxShape.Heal || shape == FxShape.Aura
