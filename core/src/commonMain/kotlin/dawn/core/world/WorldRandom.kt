package dawn.core.world

private const val FNV_OFFSET = -3750763034362895579L
private const val FNV_PRIME = 1099511628211L
private const val GOLDEN_GAMMA = -7046029254386353131L
private const val MIX_A = -4658895280553007687L
private const val MIX_B = -7723592293110705685L

/** 시드와 키만으로 정해지는 난수(FNV-1a와 SplitMix64). 플랫폼과 Kotlin 버전에 무관. */
internal class WorldRandom(
    seed: Long,
    key: String,
) {
    private var state = key.fold(FNV_OFFSET xor seed) { hash, c -> (hash xor c.code.toLong()) * FNV_PRIME }

    private fun next(): Long {
        state += GOLDEN_GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MIX_A
        z = (z xor (z ushr 27)) * MIX_B
        return z xor (z ushr 31)
    }

    fun below(bound: Int): Int = ((next() ushr 1) % bound).toInt()

    fun range(range: IntRange): Int = range.first + below(range.last - range.first + 1)

    fun <T> pick(list: List<T>): T = list[below(list.size)]
}
