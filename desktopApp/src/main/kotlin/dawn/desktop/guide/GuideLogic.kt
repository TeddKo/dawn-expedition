package dawn.desktop.guide

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.mutableStateMapOf
import dawn.core.game.Gender
import dawn.core.game.NAME_LIMIT
import dawn.core.game.nameLength
import dawn.core.usage.Tool
import dawn.desktop.game.Hire
import dawn.desktop.game.NewHero
import java.text.BreakIterator

/** [NAME_LIMIT]자까지 자른 이름. 여러 글자로 이뤄진 그림 글자는 통째로 남기거나 뺌. */
fun cutName(name: String): String {
    val trimmed = name.trim()
    val shown = BreakIterator.getCharacterInstance().apply { setText(trimmed) }
    var end = 0
    while (true) {
        val next = shown.next()
        if (next == BreakIterator.DONE || nameLength(trimmed.substring(0, next)) > NAME_LIMIT) break
        end = next
    }
    return trimmed.substring(0, end).trim()
}

/** 안내의 쪽. 순서대로 보임. */
enum class GuidePage { Name, Gender, Look, Job, Trait, Egg }

/** 안내에서 지금까지 고른 값. 뒤로 가도 남음. */
data class GuideDraft(
    val page: GuidePage = GuidePage.Name,
    val gender: Gender? = null,
    val look: Int? = null,
    val job: String? = null,
    val trait: String? = null,
    val egg: String? = null,
) {
    /** 성별 고르기. 여성과 남성은 같은 모습을 미리 고름. */
    fun choose(chosen: Gender): GuideDraft {
        val matching =
            when (chosen) {
                Gender.Female -> 0
                Gender.Male -> 1
                Gender.Undisclosed -> look
            }
        return copy(gender = chosen, look = matching)
    }

    fun next(): GuideDraft = copy(page = GuidePage.entries[minOf(page.ordinal + 1, GuidePage.entries.lastIndex)])

    fun back(): GuideDraft = copy(page = GuidePage.entries[maxOf(page.ordinal - 1, 0)])

    /** 다 골랐으면 만들 캐릭터. */
    fun hero(
        tool: Tool,
        name: String,
    ): NewHero? {
        val trimmed = cutName(name)
        if (trimmed.isEmpty()) return null
        return NewHero(
            tool,
            trimmed,
            gender ?: return null,
            look ?: return null,
            job ?: return null,
            trait ?: return null,
            egg ?: return null,
        )
    }
}

/**
 * 안내에서 고른 값. 팝업을 닫아도 앱이 끝날 때까지 남음.
 *
 * 원정대장의 값은 도구가 바뀌어도 이어지도록 null 자리에, 원정대원의 값은 도구마다 보관.
 */
class GuideMemory {
    val drafts = mutableStateMapOf<Tool?, GuideDraft>()
    val names = mutableMapOf<Tool?, TextFieldState>()

    /** 원정대장 안내를 시작한 도구. 만들거나 뒤로 나갈 때까지 최근 도구가 바뀌어도 유지. */
    var started: Tool? = null

    /** 안내를 열 수 있는 자리. 원정대장은 시작한 도구, 없으면 가장 최근에 쓴 도구 하나. */
    fun offered(hires: List<Hire>): List<Hire> {
        if (hires.firstOrNull()?.first != true) return hires
        return listOf(hires.firstOrNull { it.tool == started } ?: hires.first())
    }

    fun forget(slot: Tool?) {
        drafts.remove(slot)
        names.remove(slot)
        started = null
    }
}
