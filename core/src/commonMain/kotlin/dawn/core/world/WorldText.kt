package dawn.core.world

private val slot = Regex("""\{([^{}]*)\}""")

private const val HANGUL_FIRST = '가'
private const val HANGUL_LAST = '힣'
private const val FINALS = 28
private const val RIEUL = 8

private val josas = listOf("이/가", "은/는", "과/와", "으로/로", "이다/다", "이었/였").associateWith { it.split('/') }

/** `{이름}`을 채우고 `{이/가}` 같은 조사를 앞말의 받침에 맞춘 문장. */
fun fillText(
    template: String,
    values: Map<String, String>,
): String {
    val out = StringBuilder()
    var from = 0
    for (match in slot.findAll(template)) {
        out.append(template, from, match.range.first)
        val key = match.groupValues[1]
        val josa = josas[key]
        out.append(if (josa == null) values[key] ?: match.value else pick(josa, out.lastOrNull()))
        from = match.range.last + 1
    }
    return out.append(template, from, template.length).toString()
}

private fun pick(
    josa: List<String>,
    before: Char?,
): String {
    val final = if (before != null && before in HANGUL_FIRST..HANGUL_LAST) (before - HANGUL_FIRST) % FINALS else 0
    val plain = final == 0 || (josa[0] == "으로" && final == RIEUL)
    return if (plain) josa[1] else josa[0]
}
