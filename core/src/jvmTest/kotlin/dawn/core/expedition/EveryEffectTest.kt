package dawn.core.expedition

import dawn.core.battle.BattleResult
import dawn.core.battle.BattleUnit
import dawn.core.battle.Element
import dawn.core.battle.Mods
import dawn.core.battle.Passive
import dawn.core.battle.PassiveKind
import dawn.core.battle.Role
import dawn.core.battle.Row
import dawn.core.battle.Side
import dawn.core.battle.Skill
import dawn.core.battle.Stats
import dawn.core.battle.UnitKind
import dawn.core.battle.fight
import dawn.core.battle.parseSkill
import dawn.core.game.BATTLE_NATURES
import dawn.core.game.BATTLE_TRAITS
import dawn.core.game.Consumable
import dawn.core.game.Fighter
import dawn.core.game.GameState
import dawn.core.game.Gear
import dawn.core.game.Grade
import dawn.core.game.PathChoice
import dawn.core.game.Rune
import dawn.core.game.RuneKind
import dawn.core.game.Slot
import dawn.core.game.TraitSlot
import dawn.core.usage.Tool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val HP = 4_000L
private const val ATTACK = 100L

private fun body(
    id: String,
    kind: UnitKind = UnitKind.Pet,
    role: Role = Role.Attack,
    row: Row = Row.Front,
    element: Element = Element.Forest,
    hp: Long = HP,
    attack: Long = ATTACK,
    skills: List<Skill> = emptyList(),
    passives: List<Passive> = emptyList(),
) = BattleUnit(id, Side.Ally, row, kind, role, element, Stats(hp, attack), skills, passives)

private fun foeSkill(
    effect: String,
    cooldown: Int = 10,
    telegraph: Boolean = false,
) = parseSkill("적", effect, cooldownSeconds = cooldown, telegraph = telegraph, foe = true)

/** 회복, 보호, 방해, 처치, 쓰러짐이 모두 일어나는 상대와 아군. */
private fun foes(percent: Long): List<BattleUnit> {
    val boss =
        body(
            "boss",
            UnitKind.Boss,
            hp = HP * 6,
            attack = ATTACK / 2,
            element = Element.Flame,
            skills =
                listOf(
                    foeSkill("팀 전체에 8초 동안 초당 5% 지속 피해", 9),
                    foeSkill("자신에게 보호막 15%", 7),
                    foeSkill("8초 동안 공격 +30%", 8),
                    foeSkill("팀 전체에 30% 피해와 공격 -10% 4초", 6),
                    foeSkill("팀 전체에 회복 감소", 11),
                    foeSkill("6초 동안 공격력이 낮은 타격은 껍질에 막혀 피해 -60%", 13),
                    foeSkill("3초 동안 기를 모아 팀 전체에 150% 피해", 12, telegraph = true),
                ),
        )
    val strike = parseSkill("일격", "적 하나에게 공격력 200% 피해", cooldownSeconds = 3)
    return listOf(
        boss,
        body("weak", hp = HP / 20, element = Element.Crystal),
        body("frail1", hp = HP / 40, element = Element.Wind),
        body("frail2", hp = HP / 40, element = Element.Thunder),
        body("back", row = Row.Back, element = Element.Crystal, skills = listOf(strike)),
        body(
            "captain",
            UnitKind.Hero,
            role = Role.Guard,
            hp = HP * 2,
            skills = listOf(strike.copy(cost = 60), strike),
        ),
    ).map { it.copy(stats = it.stats.copy(hp = it.stats.hp * percent / 100, attack = it.stats.attack * percent / 100)) }
}

private fun friends(): List<BattleUnit> {
    val strike = parseSkill("일격", "적 하나에게 공격력 200% 피해", cooldownSeconds = 4)
    val bind = parseSkill("묶음", "적 하나를 2초 묶음", cooldownSeconds = 5)
    val heal = parseSkill("손길", "팀 전체 10% 회복", cooldownSeconds = 6)
    val shake = parseSkill("흔들기", "적 하나에게 공격력 100% 피해와 무력화 50", cooldownSeconds = 3)
    return listOf(
        body("shaker", row = Row.Back, element = Element.Wind, skills = listOf(shake)),
        body("medic", role = Role.Healer, row = Row.Back, element = Element.Crystal, skills = listOf(heal)),
        body("binder", row = Row.Back, element = Element.Thunder, skills = listOf(bind)),
        body("tank", role = Role.Guard, hp = HP * 2),
        body("frail", hp = HP / 8),
        body("striker", row = Row.Back, element = Element.Wind, skills = listOf(strike)),
        body("leader", UnitKind.Hero, row = Row.Back, skills = listOf(strike)),
    )
}

private fun outcomes(team: List<BattleUnit>): Sequence<BattleResult> =
    sequence {
        for (percent in listOf(100L, 40L, 250L)) {
            for (seed in 1L..4L) yield(fight(team, foes(percent), seed))
        }
    }

private fun differs(
    one: List<BattleUnit>,
    other: List<BattleUnit>,
) = outcomes(one).zip(outcomes(other)).any { (a, b) -> a != b }

/** 설명된 효과 하나하나가 전투를 바꾸는지. 전투 밖 특성과 성격은 game의 TraitTest가 확인. */
class EveryEffectTest {
    private val content = expedition.battle
    private val start = install(1, listOf(Tool.Claude))
    private val lineup = listOf(Fighter(Tool.Claude, true, 100))
    private val main = start.heroes.getValue(Tool.Claude).mainPet

    private fun hero(
        state: GameState,
        change: (dawn.core.game.Hero) -> dawn.core.game.Hero,
    ) = state.copy(heroes = state.heroes.mapValues { change(it.value) })

    /** 전직까지 마친 캐릭터의 편성. */
    private val grown =
        hero(start) {
            it.copy(
                job = "swordsman",
                xp = 3_000.0,
                paths = mapOf("swordsman" to PathChoice(NOW, 1)),
                traits = emptyList(),
            )
        }.let { it.copy(pets = mapOf(main to it.pets.getValue(main).copy(nature = "왕성함"))) }

    private fun team(state: GameState) = teamOf(state, lineup, expedition) + friends()

    /** 동료가 있을 때든 둘만 싸울 때든 전투가 달라지는지. */
    private fun changes(
        before: GameState,
        after: GameState,
    ) = differs(team(before), team(after)) ||
        differs(teamOf(before, lineup, expedition), teamOf(after, lineup, expedition))

    @Test
    fun `모든 기술의 모든 효과가 전투를 바꾼다`() {
        val skills =
            content.jobs.values.flatMap { job -> job.paths.map { it.skill } + job.skill } +
                (content.pets.values + content.beasts.values).flatMap { it.skills } +
                (content.midBosses + content.landBosses + content.gates + content.dungeonBosses).flatMap {
                    it.skills + it.phase
                } +
                (content.guardians + content.writtenBosses.values).flatMap { it.skills } +
                content.eliteTraits +
                content.landTemplates.let { it.normal + it.big + it.phase }
        val silent = mutableListOf<String>()
        for (skill in skills.distinct()) {
            val ready = skill.copy(cost = 0, cooldown = 50, below = 0)
            val spend = parseSkill("소모", "적 하나에게 공격력 300% 피해", cost = 60)

            fun with(used: Skill) =
                friends() + body("caster", UnitKind.Monster, hp = HP * 3, skills = listOf(used, spend))
            for ((index, action) in ready.actions.withIndex()) {
                val without = ready.copy(actions = ready.actions.filterIndexed { i, _ -> i != index })
                if (!differs(with(ready), with(without))) silent += "${skill.name}: $action"
            }
        }
        assertTrue(silent.isEmpty(), silent.joinToString("\n"))
    }

    @Test
    fun `모든 직업 효과와 지속 효과가 전투를 바꾼다`() {
        val passives =
            content.jobs.values
                .flatMap { job -> job.paths.map { it.passive } + job.effect }
                .distinct()
        val burn = parseSkill("불", "적 하나에게 화상 4초", cooldownSeconds = 9)
        val heal = parseSkill("손길", "팀 전체 30% 회복", cooldownSeconds = 9)
        val shield = parseSkill("막", "팀 전체에 최대 체력 12% 보호막", cooldownSeconds = 9)
        val stun = parseSkill("묶", "적 하나를 2초 묶음", cooldownSeconds = 9)
        val drain = parseSkill("흡", "10초 동안 준 피해의 30%만큼 회복", cooldownSeconds = 9)
        val wave = parseSkill("파", "모든 적에게 공격력 100% 피해와 무력화 55", cooldownSeconds = 9)

        fun with(
            passive: List<Passive>,
            row: Row,
        ) = listOf(
            body(
                "p",
                UnitKind.Hero,
                row = row,
                skills = listOf(wave, stun, burn, heal, shield, drain),
                passives = passive,
            ).let { it.copy(stats = it.stats.copy(interval = 3)) },
            body("q", role = Role.Healer, element = Element.Crystal),
            body("r", element = Element.Thunder),
            body("s", element = Element.Wind),
        )
        val silent =
            passives.filter { passive ->
                Row.entries.none { row ->
                    differs(with(listOf(passive), row), with(emptyList(), row)) ||
                        differs(with(listOf(passive), row) + friends(), with(emptyList(), row) + friends())
                }
            }
        assertTrue(silent.isEmpty(), "$silent")
    }

    @Test
    fun `전투에 붙는 모든 특성이 전투를 바꾼다`() {
        val game = expedition.game
        val petTraits =
            listOf("성스러운 손길", "수호의 맹세", "사냥꾼의 감", "공명", "굳은 인연") +
                game.traits.filter { it.endsWith("의 벗") }
        for (trait in BATTLE_TRAITS + petTraits) {
            val species =
                game.species.first {
                    when (trait) {
                        "성스러운 손길" -> it.role == "치유"
                        "수호의 맹세" -> it.role == "수호"
                        "사냥꾼의 감" -> it.role == "공격"
                        else -> !trait.endsWith("의 벗") || trait == "${it.element}의 벗"
                    }
                }
            val pet = grown.pets.getValue(main).copy(species = species.key, breakthrough = 3)
            val base = hero(grown) { it.copy(mainPet = species.key) }.copy(pets = mapOf(species.key to pet))
            val chosen = hero(base) { it.copy(traits = listOf(TraitSlot(NOW, listOf(trait), trait))) }

            assertTrue(differs(team(base), team(chosen)), trait)
        }
    }

    @Test
    fun `전투에 붙는 모든 성격이 전투를 바꾼다`() {
        val battle = BATTLE_NATURES + listOf("용맹", "강건", "민첩", "침착", "온화", "예리")
        for (nature in battle) {
            val pet = grown.pets.getValue(main)
            val role =
                when (nature) {
                    "온화" -> "치유"
                    "은밀" -> "수호"
                    else -> "공격"
                }
            val species = expedition.game.species.first { it.role == role }
            val base =
                hero(grown) { it.copy(mainPet = species.key) }
                    .copy(pets = mapOf(species.key to pet.copy(species = species.key)))
            val natured = base.copy(pets = mapOf(species.key to pet.copy(species = species.key, nature = nature)))

            assertTrue(changes(base, natured), nature)
        }
    }

    @Test
    fun `모든 룬과 장신구와 물약이 전투를 바꾼다`() {
        for (kind in RuneKind.entries) {
            val job = if (kind == RuneKind.MultiShot) "archer" else "priest"
            val base = hero(grown) { it.copy(job = job, paths = emptyMap()) }
            val runed = hero(base) { it.copy(runes = listOf(Rune(kind, 2))) }

            assertTrue(differs(team(base), team(runed)), kind.name)
        }
        for (accessory in listOf("x/Attack", "x/Guard", "x/Mana")) {
            val worn =
                grown.copy(pets = grown.pets + (main to grown.pets.getValue(main).copy(accessory = accessory)))

            assertTrue(differs(team(grown), team(worn)), accessory)
        }
        val potions =
            listOf(
                Consumable.HealthPotion,
                Consumable.ManaPotion,
                Consumable.AttackPotion,
                Consumable.DefensePotion,
                Consumable.StaggerPotion,
                Consumable.Antidote,
                Consumable.ResistPotion,
                Consumable.Elixir,
            )
        for (potion in potions) assertTrue(differs(team(grown), team(grown).drinking(listOf(potion))), potion.name)
    }

    @Test
    fun `화살 룬은 한 발을 세 발로 늘린다`() {
        val archer = hero(grown) { it.copy(job = "archer", paths = emptyMap()) }
        val runed = hero(archer) { it.copy(runes = listOf(Rune(RuneKind.MultiShot, 1))) }

        fun shots(state: GameState) =
            teamOf(state, lineup, expedition)
                .first()
                .skills
                .single()
                .actions
                .first()
                .times

        assertEquals(1, shots(archer))
        assertEquals(3, shots(runed))
    }

    @Test
    fun `신성력 물약을 마시면 신성력을 더 가지고 시작한다`() {
        val cast = parseSkill("기도", "팀 전체 1% 회복", cost = 80, cooldownSeconds = 100)
        val team = listOf(body("h", UnitKind.Hero, skills = listOf(cast)))

        fun first(units: List<BattleUnit>) =
            fight(units, foes(100), 1).events.first { it.source == 0 && it.kind.name == "Skill" }.tick

        assertTrue(first(team.drinking(listOf(Consumable.ManaPotion))) < first(team))
    }

    @Test
    fun `보스 세트 열둘은 세 부위와 여섯 부위의 효과가 서로 다르다`() {
        val bosses = expedition.game.midBosses + expedition.game.landBosses
        val slots = listOf(Slot.Weapon, Slot.Helm, Slot.Armor, Slot.Gloves, Slot.Boots, Slot.Necklace)

        fun wearing(
            boss: String,
            parts: Int,
        ): GameState {
            val gear = slots.take(parts).mapIndexed { i, slot -> Gear(i + 1, slot, Grade.Epic, 1, 0.0, boss = boss) }
            return hero(grown) { it.copy(gear = gear.associate { g -> g.slot to g.id }) }
                .copy(bag = gear.associateBy { it.id })
        }

        fun effect(state: GameState): Pair<Mods, List<Passive>> =
            teamOf(state, lineup, expedition).first().let { it.mods to it.passives }
        val effects = bosses.flatMap { listOf(effect(wearing(it, 3)), effect(wearing(it, 6))) }

        assertEquals(12, bosses.size)
        assertEquals(effects.size, effects.toSet().size)
        for (boss in bosses) {
            assertTrue(changes(wearing("없음", 3), wearing(boss, 3)), "$boss 3")
            assertTrue(changes(wearing(boss, 3), wearing(boss, 6)), "$boss 6")
        }
        val igrad = effect(wearing("잿불 용 이그라드", 6)).second
        assertTrue(igrad.any { it.kind == PassiveKind.BurnSpread })
    }
}
