package dawn.desktop.game

import dawn.core.usage.LimitReading
import dawn.core.usage.LimitStop
import dawn.core.usage.Retirement
import dawn.core.usage.Tool
import dawn.core.usage.retirementOf
import kotlin.math.roundToInt

private const val MEMBER_MILLIS = 30 * 24 * 60 * 60_000L
private const val IN_USE_MILLIS = 10 * 60_000L

/** 도구의 캐릭터를 내보내는 방식. 자동은 쓰는 동안만 출전. */
enum class Presence { Auto, Always, Rest }

/** 원정대의 캐릭터 하나. 일할 수 있으면 `retirement`는 null. */
data class Member(
    val tool: Tool,
    val retirement: Retirement?,
)

/**
 * 화면에 보이는 원정대의 구성. 모두 리타이어하면 `leader`는 null.
 *
 * `main`은 고정한 도구, 자동이면 지금 원정대장. `shown`은 장면에 보이는 캐릭터로 원정대장이 맨 앞.
 */
data class Party(
    val main: Tool,
    val leader: Tool?,
    val members: List<Member>,
    val speedPercent: Int,
    val shown: List<Tool> = listOfNotNull(leader),
    val leaderSince: Long = 0,
) {
    /** 원정대원이 원정대장을 대신하는 중인지 여부. */
    val acting: Boolean get() = leader != null && leader != main
}

/**
 * 게임을 시작하기 전의 임시 원정대. 누가 싸우는지는 게임의 `fighters`가 정하고 여기는 임시 그림만 고름.
 */
fun placeholderParty(
    pin: Tool?,
    enabled: Set<Tool>,
    readings: List<LimitReading>,
    stops: Map<Tool, LimitStop>,
    lastUsedAt: Map<Tool, Long>,
    now: Long,
    presence: Map<Tool, Presence> = emptyMap(),
    recentTokens: Map<Tool, Long> = emptyMap(),
): Party {
    fun usedWithin(
        tool: Tool,
        millis: Long,
    ) = lastUsedAt[tool]?.let { now - it <= millis } == true

    val pinned = pin?.takeIf { it in enabled }
    val known =
        Tool.entries
            .filter {
                it in enabled &&
                    (it == pinned || presence[it] == Presence.Always || usedWithin(it, MEMBER_MILLIS))
            }.ifEmpty { listOf(enabled.minOrNull() ?: Tool.Claude) }
    val members = known.map { Member(it, retirementOf(it, readings, stops[it], lastUsedAt[it], now)) }
    val working = members.filter { it.retirement == null }.map { it.tool }
    val available = working.filterNot { it != pinned && presence[it] == Presence.Rest }.ifEmpty { working }
    val latest = available.maxByOrNull { lastUsedAt[it] ?: 0 }
    val inUse = available.filter { usedWithin(it, IN_USE_MILLIS) }
    val leader =
        pinned?.takeIf { it in available }
            ?: inUse.maxByOrNull { recentTokens[it] ?: 0 }
            ?: latest
    val busy = available.filter { presence[it] == Presence.Always || it in inUse }
    val others = busy.ifEmpty { working }
    val soonest = members.minByOrNull { it.retirement?.until ?: Long.MAX_VALUE }?.tool
    return Party(
        main = pinned ?: leader ?: soonest ?: Tool.Claude,
        leader = leader,
        members = members,
        speedPercent = (100.0 * working.size / members.size).roundToInt(),
        shown = listOfNotNull(leader) + others.filterNot { it == leader },
    )
}
