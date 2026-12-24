package dawn.desktop.popup

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import dawn.core.statusbar.Activity
import dawn.core.statusbar.ActivityState
import dawn.core.usage.AlertKind
import dawn.core.usage.Health
import dawn.core.usage.HealthLevel
import dawn.core.usage.LimitId
import dawn.core.usage.LimitReading
import dawn.core.usage.LimitWindow
import dawn.core.usage.Retirement
import dawn.core.usage.Tool
import dawn.desktop.ActorStatus
import dawn.desktop.AppState
import dawn.desktop.FakeSystemServices
import dawn.desktop.deliverAlerts
import dawn.desktop.game.Member
import dawn.desktop.game.Party
import dawn.desktop.settings.AppSettings
import dawn.desktop.statusbar.sceneCaption
import dawn.desktop.statusbar.tooltipText
import dawn.desktop.text.EnStrings
import dawn.desktop.text.JaStrings
import dawn.desktop.text.KoStrings
import dawn.desktop.text.Language
import dawn.desktop.text.stringsOf
import dawn.desktop.ui.AppTheme
import dawn.desktop.ui.ControlScene
import dawn.desktop.ui.NativeScene
import dawn.desktop.usage.LinkStatus
import dawn.desktop.usage.UnlinkResult
import dawn.desktop.usage.UsageActions
import dawn.desktop.usage.UsageSnapshot
import dawn.desktop.usage.usagePicture
import java.io.File
import java.time.LocalDate
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val NOW = 1_800_000_000_000L
private const val HOUR = 3_600_000L

/** 화면 언어. 그린 화면은 `build/lang`에 남김. */
class LanguageTest {
    private val hangul = Regex("[ㄱ-ㆎ가-힣]")
    private val shots = File("build/lang")

    private val limits =
        listOf(
            LimitReading(LimitId(Tool.Claude, LimitWindow.Session), 96.0, NOW + 2 * HOUR, NOW - 2 * HOUR),
            LimitReading(LimitId(Tool.Claude, LimitWindow.Weekly, "Opus"), 20.0, NOW + 20 * HOUR, NOW),
            LimitReading(LimitId(Tool.Codex, LimitWindow.Weekly), 100.0, NOW + 30 * HOUR, NOW),
        )

    private fun state(language: Language): AppState {
        val health = Health(limits[0].id, 4, HealthLevel.Critical, NOW + 2 * HOUR, NOW - 2 * HOUR)
        val actor = ActorStatus(health, halo = false)
        val rest = Retirement(LimitWindow.Weekly, NOW + 30 * HOUR)
        return AppState(
            AppSettings(language = language, alerts = AlertKind.entries.toSet()),
            UsageSnapshot(
                limits,
                mapOf(Tool.Claude to mapOf(LocalDate.of(2027, 1, 15) to 1_234_567L)),
                emptyList(),
                0,
                emptyMap(),
                emptyMap(),
                setOf(Tool.Grok),
            ),
            actor,
            actor,
            ActivityState(Activity.Hunting, 0),
            claudeLink = LinkStatus.NotConnected,
            party = Party(Tool.Claude, Tool.Claude, listOf(Member(Tool.Claude, null), Member(Tool.Codex, rest)), 50),
            refreshedAt = NOW,
            detected = Tool.entries.toSet(),
        )
    }

    private val actions = UsageActions({}, {}, {}, { true }, { UnlinkResult.Done })

    private fun ControlScene.words(): List<String> =
        nodes().flatMap { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text }
        }

    private fun NativeScene.words(): List<String> =
        all().flatMap {
            with(it.data) { listOf(label, text, detail, time, help) + options }
        }

    private fun foreign(words: List<String>) = words.filter { hangul.containsMatchIn(it) && it != "한국어" }.distinct()

    private val screens =
        listOf(
            "usage" to PopupScreen.Usage,
            "customize" to PopupScreen.Customize,
            "accounts" to PopupScreen.Accounts,
            "settings" to PopupScreen.Settings,
        )

    @Test
    fun `자동은 운영체제 언어를 따르고 셋 밖이면 영어다`() {
        assertEquals(KoStrings, stringsOf(Language.Auto, Locale.KOREA))
        assertEquals(JaStrings, stringsOf(Language.Auto, Locale.JAPAN))
        assertEquals(EnStrings, stringsOf(Language.Auto, Locale.FRANCE))
        assertEquals(JaStrings, stringsOf(Language.Japanese, Locale.KOREA))
    }

    @Test
    fun `Windows 모양의 모든 화면을 세 언어와 두 밝기로 그린다`() {
        shots.mkdirs()
        Language.entries.drop(1).forEach { language ->
            val text = stringsOf(language)
            val copied = usagePicture(state(language), NOW, dark = false)
            ImageIO.write(copied, "png", File(shots, "${language.name.lowercase()}-copied.png"))
            listOf(false, true).forEach { dark ->
                fun shot(
                    name: String,
                    start: PopupScreen,
                    prepare: ControlScene.() -> Unit = {},
                ) = ControlScene(IntSize(360, 900)) {
                    AppTheme(dark) { PopupContent(state(language), { NOW }, actions, FakeSystemServices(), start) }
                }.use { scene ->
                    scene.prepare()
                    if (language !=
                        Language.Korean
                    ) {
                        assertEquals(emptyList(), foreign(scene.words()), "$language $name")
                    }
                    val mode = if (dark) "dark" else "light"
                    File(shots, "${language.name.lowercase()}-$mode-$name.png").writeBytes(scene.png())
                }
                screens.forEach { (name, start) -> shot(name, start) }
                shot("usage-all", PopupScreen.Usage) { click(text.allTab) }
                shot("account-claude", PopupScreen.Accounts) { click("Claude") }
                shot("account-claude-consent", PopupScreen.Accounts) {
                    click("Claude")
                    click(text.connectClaude)
                }
                (1..3).forEach { tab ->
                    shot("settings-$tab", PopupScreen.Settings) { click(text.settingsTabs[tab]) }
                }
            }
        }
    }

    @Test
    fun `macOS 모양의 항목에도 다른 언어의 글이 섞이지 않는다`() {
        listOf(Language.English, Language.Japanese).forEach { language ->
            val text = stringsOf(language)
            screens.forEach { (name, start) ->
                NativeScene { PopupContent(state(language), { NOW }, actions, FakeSystemServices(), start) }.use {
                    assertEquals(emptyList(), foreign(it.words()), "$language $name")
                    if (start == PopupScreen.Usage) {
                        it.act(text.view, "1")
                        assertEquals(emptyList(), foreign(it.words()), "$language all")
                    }
                    if (start == PopupScreen.Settings) {
                        (1..3).forEach { tab ->
                            it.act(text.settingsTabsName, "$tab")
                            assertEquals(emptyList(), foreign(it.words()), "$language settings $tab")
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `언어를 바꾸면 열린 화면이 바로 바뀐다`() {
        var state = androidx.compose.runtime.mutableStateOf(state(Language.Korean))
        val changing =
            UsageActions({
            }, {}, {
                state.value =
                    state.value.copy(
                        settings = it(state.value.settings),
                    )
            }, { true }, { UnlinkResult.Done })
        NativeScene { PopupContent(state.value, { NOW }, changing, FakeSystemServices(), PopupScreen.Settings) }.use {
            it.act("언어", "2")
            assertEquals(Language.English, state.value.settings.language)
            assertNotNull(it.find("Language"))
        }
    }

    @Test
    fun `툴팁, 알림, 장면 설명도 고른 언어다`() {
        listOf(Language.English, Language.Japanese).forEach { language ->
            val state = state(language)
            val words = mutableListOf(tooltipText(state, LocalDate.of(2027, 1, 15)), sceneCaption(state, NOW))
            deliverAlerts(state, NOW) { title, body -> words.add(title).also { words.add(body) } }
            assertTrue(words.size > 2)
            assertEquals(emptyList(), foreign(words), "$language")
        }
    }
}
