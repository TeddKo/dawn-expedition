package dawn.core.battle

import java.io.File

internal fun asset(path: String): String = File("../assets/$path").readText()

internal val content: BattleContent by lazy {
    parseBattleContent(
        keepersJson = asset("keepers/keepers.json"),
        monstersJson = asset("monsters/monsters.json"),
        beastsJson = asset("beasts/beasts.json"),
        bossesJson = asset("bosses/bosses.json"),
        phasesJson = asset("bosses/phases.json"),
        landSkillsJson = asset("world/boss_skills.json"),
    )
}
