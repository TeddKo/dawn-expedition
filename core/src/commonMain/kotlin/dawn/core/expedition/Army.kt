package dawn.core.expedition

import dawn.core.battle.ActionKind
import dawn.core.battle.BattleContent
import dawn.core.battle.BattleTuning
import dawn.core.battle.BattleUnit
import dawn.core.battle.Mods
import dawn.core.battle.Passive
import dawn.core.battle.PassiveKind
import dawn.core.battle.Skill
import dawn.core.battle.Trait
import dawn.core.battle.beastUnit
import dawn.core.battle.heroUnit
import dawn.core.battle.petUnit
import dawn.core.battle.withTraits
import dawn.core.game.Actor
import dawn.core.game.ActorStats
import dawn.core.game.Consumable
import dawn.core.game.Fighter
import dawn.core.game.GameState
import dawn.core.game.JobUnlock
import dawn.core.game.Modifier
import dawn.core.game.RuneKind
import dawn.core.game.actorStats
import dawn.core.game.beastRef
import dawn.core.game.heroLevel
import dawn.core.game.petLevel
import dawn.core.game.petStage
import dawn.core.game.slotOpen
import kotlin.math.roundToInt

private const val BASE_ATTACK = 10.0
private const val BASE_HEALTH = 100.0
private const val AWAKENED_ENERGY = 120
private const val HERO_HEAL_BELOW = 60
private const val FULL_SET = 6
private const val VOLLEY = 3
private const val VOLLEY_STEP = 5
private const val COVER_STEP = 10
private const val MANA_ENERGY = 30
private const val TICKS = BattleTuning.TICKS_PER_SECOND

private fun bonus(
    kind: PassiveKind,
    value: Int,
    limit: Int = 0,
) = Mods(passives = listOf(Passive(kind, value, limit)))

/** 증표 보스 세트의 세 부위와 여섯 부위 효과. 중간보스 다음 지역 보스의 지역 순서. */
private val SETS =
    listOf(
        bonus(PassiveKind.Execute, 20, 30) to bonus(PassiveKind.Crit, 15),
        bonus(PassiveKind.StartShield, 8) to bonus(PassiveKind.ShieldedFoe, 30),
        bonus(PassiveKind.LowHpAttack, 20, 50) to bonus(PassiveKind.SelfLateAttack, 20, 20 * TICKS),
        bonus(PassiveKind.Counter, 40) to bonus(PassiveKind.EarlyTaken, 20, 10 * TICKS),
        Mods(hp = 12) to bonus(PassiveKind.AllyDownAttack, 25),
        bonus(PassiveKind.Evade, 8) to bonus(PassiveKind.ExtraAction, 12),
        bonus(PassiveKind.TeamHeal, 10) to bonus(PassiveKind.LowHpTaken, 25, 50),
        bonus(PassiveKind.FirstHit, 40) to bonus(PassiveKind.FirstCastTwice, 1),
        bonus(PassiveKind.DotDamage, 15) to bonus(PassiveKind.BurnSpread, 1),
        bonus(PassiveKind.ControlledFoe, 20) to bonus(PassiveKind.TeamInterval, 5),
        bonus(PassiveKind.WeakElementTaken, 20) to bonus(PassiveKind.LateAttack, 15, 25 * TICKS),
        bonus(PassiveKind.CastAttack, 12, 5 * TICKS) to bonus(PassiveKind.TeamCooldown, 12),
    )

/**
 * 지금 [fighters]로 꾸린 전투 편성.
 *
 * 캐릭터마다 한 명, 원정대장의 메인 환수, 열린 동료 자리 둘. 캐릭터가 없으면 빈 편성. 능력치는 [actorStats]를 직업의 기본값에 곱한 값.
 */
fun teamOf(
    state: GameState,
    fighters: List<Fighter>,
    content: ExpeditionContent,
): List<BattleUnit> {
    val battle = content.battle
    val heroes = fighters.mapNotNull { keeper(state, it, content) }
    if (heroes.isEmpty()) return emptyList()
    val main = state.heroes[fighters.firstOrNull()?.tool]?.mainPet
    val companions =
        state.companions
            .filterIndexed { slot, _ -> slotOpen(state, slot, content.game) }
            .filterNotNull()
            .filter { it != main }
    val others =
        (listOfNotNull(main) + companions).mapNotNull { ref ->
            val beast = state.beasts.values.firstOrNull { beastRef(it.id) == ref }
            if (beast == null) {
                pet(state, ref, content)
            } else {
                actorStats(state, Actor.Captured(beast.id), content.game)?.let {
                    battle.beastUnit(beast.species, "beast:${beast.id}").with(it, battle)
                }
            }
        }
    return heroes + others
}

private fun keeper(
    state: GameState,
    fighter: Fighter,
    content: ExpeditionContent,
): BattleUnit? {
    val hero = state.heroes[fighter.tool] ?: return null
    val stats = actorStats(state, Actor.Keeper(fighter.tool, fighter.powerPercent), content.game) ?: return null
    val level = heroLevel(state, fighter.tool, content.game)
    val path = if (level >= JobUnlock.Path.level) hero.paths[hero.job]?.chosen?.plus(1) ?: 0 else 0
    val unit = content.battle.heroUnit(hero.job, path, "hero:${fighter.tool}")
    val advanced =
        content.battle.jobs
            .getValue(hero.job)
            .paths
            .getOrNull(path - 1)
    val locked =
        listOfNotNull(
            content.battle.jobs
                .getValue(hero.job)
                .skill
                .takeIf { level < JobUnlock.Skill.level },
        )
    val gated =
        unit.copy(
            skills = unit.skills - locked.toSet(),
            passives =
                unit.passives -
                    listOfNotNull(advanced?.passive?.takeIf { level < JobUnlock.Passive.level }).toSet(),
            energyMax = if (level >= JobUnlock.Awakening.level) AWAKENED_ENERGY else unit.energyMax,
            healBelow = HERO_HEAL_BELOW,
        )
    val percent = BattleTuning.jobPercent[hero.job] ?: 100
    return gated.with(stats, content.battle).scaled(percent.toLong())
}

private fun pet(
    state: GameState,
    key: String,
    content: ExpeditionContent,
): BattleUnit? {
    val owned = state.pets[key] ?: return null
    val stats = actorStats(state, Actor.Summoned(key), content.game) ?: return null
    val stage = petStage(petLevel(state, owned, content.game))
    return content.battle
        .petUnit(key, stage, "pet:$key")
        .copy(breakthrough = owned.breakthrough)
        .with(stats, content.battle)
}

private fun ActorStats.percentOf(modifier: Modifier): Int = percent[modifier]?.roundToInt() ?: 0

private fun BattleUnit.with(
    actor: ActorStats,
    battle: BattleContent,
): BattleUnit {
    val scale = BattleTuning.TEAM_PERCENT / 100.0
    val passives =
        listOfNotNull(
            actor.percentOf(Modifier.BossDamage).takeIf { it > 0 }?.let { Passive(PassiveKind.BossDamage, it) },
            actor.percentOf(Modifier.Burn).takeIf { it > 0 }?.let { Passive(PassiveKind.DotDamage, it) },
        )
    val mods =
        Mods(
            heal = actor.percentOf(Modifier.Healing),
            crit = actor.percentOf(Modifier.Crit),
            skill = actor.percentOf(Modifier.SkillPower),
            stagger = actor.percentOf(Modifier.Stagger),
        )
    val mana = 100 + actor.percentOf(Modifier.Mana)
    val built =
        copy(
            skills = skills.map { it.copy(cost = it.cost * 100 / mana) },
            stats =
                stats.copy(
                    hp = (stats.hp * actor.health / BASE_HEALTH * scale).toLong(),
                    attack = (stats.attack * actor.attack / BASE_ATTACK * scale).toLong(),
                    interval = (stats.interval / actor.speed).roundToInt(),
                ),
            mods = this.mods + mods,
            passives = this.passives + passives,
            energyMax = energyMax * mana / 100,
        )
    return actor.keys.fold(built) { unit, key -> unit.withKey(key, battle) }
}

private fun BattleUnit.withKey(
    key: String,
    battle: BattleContent,
): BattleUnit {
    val parts = key.split(':')

    return when (parts[0]) {
        "trait" -> {
            listOf(this).withTraits(listOfNotNull(battle.traits[parts[1]])).first()
        }

        "nature" -> {
            val nature = battle.natures[parts[1]] ?: return this
            val delayed = Trait(Mods(passives = nature.mods.passives), nature.scope)
            listOf(this).withTraits(listOf(delayed)).first()
        }

        "set" -> {
            val bosses = (battle.midBosses + battle.landBosses).map { it.name }
            val set = SETS.getOrNull(bosses.indexOf(parts[1])) ?: return this
            val effect = if (parts[2].toInt() >= FULL_SET) set.second else set.first
            copy(mods = mods + effect.copy(passives = emptyList()), passives = passives + effect.passives)
        }

        "rune" -> {
            runed(RuneKind.valueOf(parts[1]), parts[2].toInt())
        }

        else -> {
            this
        }
    }
}

/** 화살 룬은 스킬의 한 발을 [VOLLEY]발로 나누고, 치유 룬은 회복에 보호막을 더함. */
private fun BattleUnit.runed(
    kind: RuneKind,
    level: Int,
): BattleUnit =
    when (kind) {
        RuneKind.MultiShot -> {
            copy(skills = skills.map { it.volley(100 + VOLLEY_STEP * level) })
        }

        RuneKind.HealShield -> {
            copy(passives = passives + Passive(PassiveKind.HealShield, COVER_STEP * level))
        }
    }

private fun Skill.volley(percent: Int): Skill =
    copy(
        actions =
            actions.map {
                if (it.kind != ActionKind.Damage) {
                    it
                } else {
                    it.copy(times = it.times * VOLLEY, value = it.value * percent / (100 * VOLLEY))
                }
            },
    )

/** 마신 물약의 효과. 팀 전체에 붙음. */
internal fun List<BattleUnit>.drinking(potions: List<Consumable>): List<BattleUnit> {
    val mods =
        potions.fold(Mods()) { sum, potion ->
            sum +
                when (potion) {
                    Consumable.HealthPotion -> Mods(hp = 15)
                    Consumable.AttackPotion -> Mods(attack = 15)
                    Consumable.DefensePotion -> Mods(taken = -15)
                    Consumable.StaggerPotion -> Mods(stagger = 30)
                    Consumable.ManaPotion -> bonus(PassiveKind.StartEnergy, MANA_ENERGY)
                    Consumable.Antidote, Consumable.ResistPotion -> Mods(taken = -5)
                    Consumable.Elixir -> Mods(hp = 25, attack = 10)
                    else -> Mods()
                }
        }
    if (mods == Mods()) return this
    return map { it.copy(mods = it.mods + mods.copy(passives = emptyList()), passives = it.passives + mods.passives) }
}
