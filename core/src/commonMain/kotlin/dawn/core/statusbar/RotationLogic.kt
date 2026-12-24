package dawn.core.statusbar

import dawn.core.usage.HealthLevel

private val urgent = setOf(HealthLevel.Critical, HealthLevel.Down)

/**
 * [wave]번째 판에 상태바의 둘째 자리에 설 캐릭터. 0번 원정대장은 첫 자리에 고정이고 혼자면 null.
 *
 * 나머지가 판마다 차례로 서며 기력이 위험하거나 쓰러진 캐릭터가 차례의 앞.
 */
fun secondSlotOf(
    levels: List<HealthLevel?>,
    wave: Int,
): Int? {
    val others = (1 until levels.size).sortedBy { if (levels[it] in urgent) 0 else 1 }
    return if (others.isEmpty()) null else others[wave.mod(others.size)]
}
