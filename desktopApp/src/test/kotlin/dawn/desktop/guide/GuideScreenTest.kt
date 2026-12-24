package dawn.desktop.guide

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import dawn.core.game.GameState
import dawn.core.game.Gender
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.FakeSystemServices
import dawn.desktop.game.Choice
import dawn.desktop.game.Hire
import dawn.desktop.game.NewHero
import dawn.desktop.game.hiresOf
import dawn.desktop.game.viewAssets
import dawn.desktop.popup.PopupContent
import dawn.desktop.popup.PopupScreen
import dawn.desktop.settings.AppSettings
import dawn.desktop.text.KoStrings
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.NativeScene
import dawn.desktop.ui.NodeKind
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.UsageSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GuideScreenTest {
    private val hire =
        Hire(
            Tool.Claude,
            first = true,
            jobs = listOf(Choice("swordsman", "검사", "앞줄"), Choice("archer", "궁수", "뒷줄")),
            traits = listOf(Choice("자애", "자애", "설명")),
            eggs = listOf(Choice("moru", "모루", "숲", "moru-1")),
        )
    private val made = mutableListOf<NewHero>()
    private var state by mutableStateOf(
        AppState(
            AppSettings(),
            UsageSnapshot(emptyList(), emptyMap(), emptyList(), 0, emptyMap(), emptyMap(), emptySet()),
            ActorStatus(null, false),
            ActorStatus(null, false),
            ActivityState(Activity.Resting, 0),
            hires = listOf(hire),
        ),
    )
    private val actions =
        UsageActions({}, {}, {}, { true }, { UnlinkResult.Done }, create = { made += it })

    private fun popup() = NativeScene { PopupContent(state, { 0 }, actions, FakeSystemServices(), PopupScreen.Usage) }

    private fun NativeScene.title() = all().first { it.data.kind == NodeKind.Screen }.data.label

    private fun NativeScene.choices() = all().filter { it.data.kind == NodeKind.Choice }

    @Test
    fun `줄을 눌러 안내를 열고 한 쪽에서 하나씩 골라 만든다`(): Unit =
        popup().use { popup ->
            assertNotNull(popup.find(KoStrings.hireFirst))
            popup.act(KoStrings.hireFirst)
            assertEquals("이름", popup.title())
            popup.act(KoStrings.next)
            popup.act("여성")
            assertEquals(2, popup.choices().size)
            assertTrue(popup.choices().all { it.data.text.isNotEmpty() }, "모습은 그림과 함께 보임")
            popup.act("모습 2")
            popup.act("궁수")
            popup.act("자애")
            assertEquals(false, popup.node(KoStrings.hatch).data.enabled)
            popup.act("모루")
            assertEquals(true, popup.node("모루").data.on)
            popup.act(KoStrings.hatch)
            assertEquals(
                listOf(NewHero(Tool.Claude, KoStrings.defaultHeroName, Gender.Female, 1, "archer", "자애", "moru")),
                made,
            )
            assertNotNull(popup.find(KoStrings.hireFirst))
        }

    @Test
    fun `고르기를 두 번 눌러도 다음 쪽의 값까지 고르지 않는다`() {
        var now = 0L
        NativeScene(clock = { now }) {
            PopupContent(state, { 0 }, actions, FakeSystemServices(), PopupScreen.Usage)
        }.use { popup ->
            popup.act(KoStrings.hireFirst)
            now += 400
            popup.act(KoStrings.next)
            now += 400
            popup.act("여성")
            now += 100
            popup.act("모습 2")
            assertEquals("모습", popup.title())
            now += 300
            popup.act("모습 2")
            now += 100
            popup.act("궁수")
            assertEquals("직업", popup.title())
        }
    }

    @Test
    fun `다듬으면 빈 이름으로는 다음으로 가지 못한다`(): Unit =
        popup().use { popup ->
            popup.act(KoStrings.hireFirst)
            popup.type("e" + Char(0x301).toString().repeat(20))
            assertEquals(false, popup.node(KoStrings.next).data.enabled)
        }

    @Test
    fun `뒤로 가면 고른 값이 남고 첫 쪽에서 뒤로 가면 아무것도 만들지 않고 나간다`(): Unit =
        popup().use { popup ->
            popup.act(KoStrings.hireFirst)
            popup.act(KoStrings.next)
            popup.act("남성")
            popup.act("모습", "back")
            assertEquals(true, popup.node("남성").data.on)
            popup.act("성별", "back")
            assertEquals("이름", popup.title())
            popup.act("이름", "back")
            assertNotNull(popup.find(KoStrings.hireFirst))
            assertEquals(emptyList(), made)
        }

    @Test
    fun `Windows 모양에서 키보드만으로 열고 골라 만든다`(): Unit =
        ControlScene(IntSize(360, 600)) {
            AppTheme(dark = false) { PopupContent(state, { 0 }, actions, FakeSystemServices(), PopupScreen.Usage) }
        }.use { scene ->
            fun SemanticsNode.words(): List<String> =
                config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                    children.flatMap { it.words() }

            fun choose(name: String) {
                repeat(30) {
                    val focused = scene.nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Focused) == true }
                    if (focused != null && name in focused.words()) {
                        scene.press(Key.Enter)
                        return
                    }
                    scene.press(Key.Tab)
                }
                error("키보드로 닿지 않음: $name")
            }
            listOf(KoStrings.hireStart, KoStrings.next, "여성", "모습 2", "궁수", "자애", "모루", KoStrings.hatch)
                .forEach(::choose)
            assertEquals(1, made.size)
        }

    @Test
    fun `성별을 고르면 모습 쪽에서 같은 모습이 미리 골라진다`(): Unit =
        popup().use { popup ->
            popup.act(KoStrings.hireFirst)
            popup.act(KoStrings.next)
            popup.act("남성")
            assertEquals(true, popup.node("모습 2").data.on)
            popup.act("모습", "back")
            popup.act("여성")
            assertEquals(true, popup.node("모습 1").data.on)
        }

    @Test
    fun `팝업을 닫았다 열어도 고른 값이 남는다`() {
        val memory = GuideMemory()

        fun again() =
            NativeScene {
                PopupContent(state, { 0 }, actions, FakeSystemServices(), PopupScreen.Usage, guide = memory)
            }
        again().use { popup ->
            popup.act(KoStrings.hireFirst)
            popup.type("별")
            popup.act(KoStrings.next)
            popup.act("여성")
        }
        again().use { popup ->
            popup.act(KoStrings.hireFirst)
            assertEquals("모습", popup.title())
            popup.act("모습", "back")
            popup.act("성별", "back")
            assertEquals(
                "별",
                popup
                    .all()
                    .single { it.data.kind == NodeKind.Field }
                    .data.text,
            )
        }
    }

    private fun usedAt(
        claude: Long,
        codex: Long,
    ) {
        val usage =
            UsageSnapshot(
                emptyList(),
                emptyMap(),
                emptyList(),
                0,
                mapOf(Tool.Claude to claude, Tool.Codex to codex),
                emptyMap(),
                emptySet(),
            )
        state = state.copy(hires = hiresOf(GameState(seed = 7), viewAssets, usage, emptySet(), "ko"))
    }

    private fun NativeScene.field() = all().single { it.data.kind == NodeKind.Field }.data.text

    private fun NativeScene.finish(egg: String) {
        act(
            state.hires
                .first()
                .traits
                .first()
                .name,
        )
        act(egg)
        act(KoStrings.hatch)
    }

    @Test
    fun `안내 도중에 다른 도구가 더 최근이 되어도 쪽과 도구가 그대로다`() {
        usedAt(claude = 2, codex = 1)
        val eggs = state.hires.first().eggs
        popup().use { popup ->
            popup.act(KoStrings.hireFirst)
            popup.type("별")
            popup.act(KoStrings.next)
            popup.act("여성")
            usedAt(claude = 2, codex = 3)
            popup.redraw()
            assertEquals("모습", popup.title())
            popup.act("모습 1")
            popup.act(
                state.hires
                    .first()
                    .jobs
                    .first()
                    .name,
            )
            popup.finish(eggs.first().name)
            assertEquals(Tool.Claude to "별", made.single().let { it.tool to it.name })
        }
    }

    @Test
    fun `팝업을 닫은 사이에 다른 도구를 써도 시작한 안내가 다시 열린다`() {
        usedAt(claude = 2, codex = 1)
        val memory = GuideMemory()

        fun again() =
            NativeScene {
                PopupContent(state, { 0 }, actions, FakeSystemServices(), PopupScreen.Usage, guide = memory)
            }
        again().use { popup ->
            popup.act(KoStrings.hireFirst)
            popup.type("별")
        }
        usedAt(claude = 2, codex = 3)
        again().use { popup ->
            assertEquals(1, popup.all().count { it.data.text == KoStrings.hireStart })
            popup.act(KoStrings.hireFirst)
            assertEquals("별", popup.field())
            assertEquals(Tool.Claude, memory.started)
        }
    }

    @Test
    fun `뒤로 나갔다 오면 최근 도구로 바뀌고 고른 값은 남되 그 도구에 없는 알은 다시 고른다`() {
        usedAt(claude = 2, codex = 1)
        popup().use { popup ->
            popup.act(KoStrings.hireFirst)
            popup.type("별")
            popup.act(KoStrings.next)
            popup.act("여성")
            popup.act("모습 1")
            popup.act(
                state.hires
                    .first()
                    .jobs
                    .first()
                    .name,
            )
            popup.act(
                state.hires
                    .first()
                    .traits
                    .first()
                    .name,
            )
            val others =
                state.hires
                    .single { it.first && it.tool == Tool.Codex }
                    .eggs
                    .map { it.key }
            val claudeEgg =
                state.hires
                    .first()
                    .eggs
                    .first { it.key !in others }
            popup.act(claudeEgg.name)
            repeat(5) { popup.act(popup.title(), "back") }
            popup.act("이름", "back")
            usedAt(claude = 2, codex = 3)
            popup.redraw()
            val codexEggs = state.hires.first().eggs
            assertTrue(codexEggs.none { it.key == claudeEgg.key })
            popup.act(KoStrings.hireFirst)
            assertEquals("별", popup.field())
            popup.act(KoStrings.next)
            popup.act("여성")
            popup.act("모습 1")
            popup.act(
                state.hires
                    .first()
                    .jobs
                    .first()
                    .name,
            )
            popup.act(
                state.hires
                    .first()
                    .traits
                    .first()
                    .name,
            )
            assertEquals(false, popup.node(KoStrings.hatch).data.enabled)
            popup.act(codexEggs.first().name)
            popup.act(KoStrings.hatch)
            assertEquals(Tool.Codex to "별", made.single().let { it.tool to it.name })
        }
    }

    @Test
    fun `만들 자리가 없으면 줄이 없다`() {
        state = state.copy(hires = emptyList())
        popup().use { assertNull(it.find(KoStrings.hireFirst)) }
    }
}
