package dawn.desktop.statusbar

import dawn.core.statusbar.Activity
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitWindow
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.game.CastMember
import dawn.desktop.settings.NumberSource
import dawn.desktop.text.text
import java.time.LocalDate
import java.util.Locale

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR

/** 앱 상태에 해당하는 상태바 그림. */
fun pictureOf(
    state: AppState,
    frame: Int,
    dark: Boolean,
    stage: Int = 1,
    now: Long = 0,
): StatusBarPicture {
    val source =
        when (state.settings.numberSource) {
            NumberSource.Pet -> state.pet
            NumberSource.Hero -> state.hero
            NumberSource.Today, NumberSource.Off -> null
        }
    val activity = state.activity.activity
    val party = state.party
    val retirement =
        party.members
            .find { it.tool == party.main }
            ?.retirement
            ?.takeIf { activity == Activity.Retired }
    val timeLeft =
        retirement
            ?.until
            ?.takeIf { state.settings.numberSource != NumberSource.Off }
            ?.let { timeLeftText(it - now) }
    val picture =
        StatusBarPicture(
            activity = activity,
            frame = frame,
            number = source?.health?.leftPercent,
            dark = dark,
            hero = look(state.hero),
            pet = look(state.pet),
            numberLevel = source?.health?.level.takeIf { activity != Activity.Retired },
            stage = stage,
            rest = retirement?.window ?: LimitWindow.Session,
            timeLeft = timeLeft.orEmpty(),
            tool = party.leader ?: party.main,
            acting = party.acting,
            others = state.allies.map { PartyActor(spritesFor(state, it.tool).first, look(it.status)) },
            sprites = state.sprites[party.leader ?: party.main],
        )
    val game = state.game ?: return picture
    val now2 = picture.copy(stage = game.stage, reel = game.reel).standing(state, game.lineup)
    // 전투를 보이는 동안에는 그 전투에 나간 편성.
    return if (replayed(now2) == null) now2 else now2.standing(state, game.reelCast)
}

/** [cast]를 세운 그림. 싸울 캐릭터가 없으면 그대로. */
private fun StatusBarPicture.standing(
    state: AppState,
    cast: List<CastMember>,
): StatusBarPicture {
    val leader = cast.firstOrNull() ?: return this
    val second = cast.getOrElse(1) { leader }
    return copy(
        sprites = leader.sprite to second.sprite,
        others =
            cast.drop(2).map { member ->
                val status = state.allies.firstOrNull { it.tool == member.tool }?.status
                PartyActor(member.sprite, status?.let(::look) ?: ActorLook(null, null, false))
            },
    )
}

/** 만든 캐릭터의 그림, 만들기 전에는 임시 모습. */
private fun spritesFor(
    state: AppState,
    tool: Tool,
) = state.sprites[tool] ?: spriteKeysOf(tool)

/** 상태에 맞는 상태바 프레임 간격. */
internal fun frameMillisOf(state: AppState): Long {
    val activity = state.activity.activity
    val actors = listOf(state.hero, state.pet) + state.allies.map { it.status }
    val worn = actors.all { it.health?.level == HealthLevel.Down }
    return frameMillisOf(activity, worn && activity != Activity.Retired)
}

/** 하루 미만은 시:분, 그 이상은 일 수. */
private fun timeLeftText(millis: Long): String {
    val minutes = millis.coerceAtLeast(0) / 60_000
    return if (minutes < MINUTES_PER_DAY) {
        "%d:%02d".format(Locale.US, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
    } else {
        "${minutes / MINUTES_PER_DAY}D"
    }
}

/** 환수의 기력을 알리는 툴팁. 기력이 없으면 오늘 토큰. */
fun tooltipText(
    state: AppState,
    today: LocalDate,
): String {
    state.pet.health?.let { health ->
        val name = state.settings.toolNames[health.id.tool] ?: health.id.tool.name
        return state.settings.text.petEnergy(name, health.leftPercent)
    }
    val usage = state.usage ?: return state.settings.text.appName
    val tokens = usage.tokensByDay.values.sumOf { it[today] ?: 0 }
    return state.settings.text.todayTokens("%.1f".format(Locale.US, tokens / 1_000_000.0))
}

private fun look(actor: ActorStatus) =
    ActorLook(actor.health?.let { it.leftPercent / 100f }, actor.health?.level, actor.halo)
