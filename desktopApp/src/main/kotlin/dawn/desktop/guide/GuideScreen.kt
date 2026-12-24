package dawn.desktop.guide

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dawn.core.game.Gender
import dawn.core.game.NAME_LIMIT
import dawn.core.game.nameLength
import dawn.core.usage.Tool
import dawn.desktop.AppState
import dawn.desktop.game.Choice
import dawn.desktop.game.Hire
import dawn.desktop.game.NewHero
import dawn.desktop.game.jobSprite
import dawn.desktop.statusbar.spriteOf
import dawn.desktop.text.LocalStrings
import dawn.desktop.text.Strings
import dawn.desktop.text.text
import dawn.desktop.ui.AppButton
import dawn.desktop.ui.AppChoice
import dawn.desktop.ui.AppScreen
import dawn.desktop.ui.AppText
import dawn.desktop.ui.AppTextField
import dawn.desktop.ui.rememberSettled

/** 모습을 고를 때는 직업을 아직 몰라 대신 보여주는 직업. */
private const val LOOK_JOB = "swordsman"
private const val LOOKS = 2

/**
 * [tool] 캐릭터를 만드는 안내. 한 쪽에서 하나만 고름.
 *
 * 만든 뒤와 첫 쪽에서 뒤로 가면 [onLeave].
 */
@Composable
fun GuideScreen(
    state: AppState,
    tool: Tool?,
    memory: GuideMemory,
    onCreate: (NewHero) -> Unit,
    onLeave: () -> Unit,
) {
    val text = state.settings.text
    val hire = state.hires.firstOrNull { it.tool == tool }
    if (hire == null) {
        AppScreen(text.appName, onBack = onLeave) {}
        return
    }
    val slot = hire.tool.takeUnless { hire.first }
    if (hire.first) memory.started = hire.tool
    val saved = memory.drafts[slot] ?: GuideDraft()
    val draft = saved.copy(egg = saved.egg?.takeIf { egg -> hire.eggs.any { it.key == egg } })
    val keep = { next: GuideDraft -> memory.drafts[slot] = next }
    val name = remember(slot) { memory.names.getOrPut(slot) { TextFieldState(text.defaultHeroName) } }
    val page = draft.page
    val leave = {
        memory.started = null
        onLeave()
    }
    AppScreen(
        text.guideTitles[page.ordinal],
        onBack = { if (page == GuidePage.Name) leave() else keep(draft.back()) },
        header = { AppText(text.guideHints[page.ordinal], dim = true) },
        leading = { AppText("${page.ordinal + 1} / ${GuidePage.entries.size}", dim = true) },
        footer = {
            if (page == GuidePage.Name) NextButton(name, text.next) { keep(draft.next()) }
            if (page == GuidePage.Egg) {
                AppButton(
                    text.hatch,
                    {
                        draft.hero(hire.tool, name.text.toString())?.let {
                            onCreate(it)
                            onLeave()
                            memory.forget(slot)
                        }
                    },
                    enabled = draft.egg != null,
                )
            }
        },
    ) {
        if (page == GuidePage.Name) {
            AppTextField(name, text.heroName)
            NameCount(name)
        } else {
            Choices(hire, draft, text, keep)
        }
    }
}

/** 이름은 글자를 칠 때마다 바뀌어 이 함수 안에서만 읽음. */
@Composable
private fun NextButton(
    name: TextFieldState,
    label: String,
    onClick: () -> Unit,
) = AppButton(label, onClick, enabled = cutName(name.text.toString()).isNotEmpty())

/** 쓴 글자 수와 한도. */
@Composable
private fun NameCount(name: TextFieldState) {
    val words = LocalStrings.current.quest
    AppText(words.nameCount(nameLength(name.text.toString().trim()), NAME_LIMIT), dim = true)
}

@Composable
private fun Choices(
    hire: Hire,
    draft: GuideDraft,
    text: Strings,
    onDraft: (GuideDraft) -> Unit,
) {
    val settled = rememberSettled(draft.page)

    /** 두 번 누름의 둘째가 다음 쪽의 값을 고르지 않도록 방금 열린 쪽은 받지 않음. */
    fun pick(chosen: GuideDraft) {
        if (settled()) onDraft(chosen.next())
    }
    when (draft.page) {
        GuidePage.Name -> {}

        GuidePage.Gender -> {
            Gender.entries.forEach { gender ->
                AppChoice(text.genders[gender.ordinal], selected = draft.gender == gender) {
                    pick(draft.choose(gender))
                }
            }
        }

        GuidePage.Look -> {
            repeat(LOOKS) { look ->
                val picture = spriteOf(jobSprite(LOOK_JOB, look))
                AppChoice(text.lookName(look + 1), picture = picture, selected = draft.look == look) {
                    pick(draft.copy(look = look))
                }
            }
        }

        GuidePage.Job -> {
            hire.jobs.forEach { job ->
                val picture = spriteOf(jobSprite(job.key, draft.look ?: 0))
                AppChoice(job.name, job.detail, picture, draft.job == job.key) { pick(draft.copy(job = job.key)) }
            }
        }

        GuidePage.Trait -> {
            hire.traits.forEach { trait ->
                Option(trait, draft.trait) { pick(draft.copy(trait = trait.key)) }
            }
        }

        GuidePage.Egg -> {
            // 알은 다시 고를 수 없어 고른 뒤 단추로 확정.
            hire.eggs.forEach { egg ->
                Option(egg, draft.egg) { onDraft(draft.copy(egg = egg.key)) }
            }
        }
    }
}

@Composable
private fun Option(
    choice: Choice,
    chosen: String?,
    onClick: () -> Unit,
) {
    val picture = choice.picture.takeIf { it.isNotEmpty() }?.let(::spriteOf)
    AppChoice(choice.name, choice.detail, picture, chosen == choice.key, onClick)
}
