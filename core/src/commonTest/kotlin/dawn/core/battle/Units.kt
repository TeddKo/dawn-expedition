package dawn.core.battle

internal fun unit(
    id: String,
    side: Side,
    hp: Long = 1000,
    attack: Long = 100,
    kind: UnitKind = UnitKind.Pet,
    role: Role = Role.Attack,
    row: Row = Row.Front,
    element: Element = Element.Forest,
    skills: List<Skill> = emptyList(),
    passives: List<Passive> = emptyList(),
    mods: Mods = Mods(),
) = BattleUnit(id, side, row, kind, role, element, Stats(hp, attack), skills, passives, mods)

internal fun skill(
    effect: String,
    cost: Int = 0,
    cooldown: Int = 0,
    telegraph: Boolean = false,
    below: Int = 0,
    foe: Boolean = false,
) = parseSkill("기술", effect, cost, cooldown, telegraph, below, foe)
