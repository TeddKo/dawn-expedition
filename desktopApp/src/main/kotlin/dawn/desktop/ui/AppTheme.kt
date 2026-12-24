package dawn.desktop.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

internal val isMac = System.getProperty("os.name").startsWith("Mac")

/** 화면 컴포넌트를 그리는 방식. Mac은 SwiftUI에 넘기는 항목, Windows는 Compose로 그린 Fluent 모양. */
enum class UiStyle { Mac, Windows }

internal val LocalUiStyle = staticCompositionLocalOf { UiStyle.Windows }

/** Compose로 그리는 화면의 테마. */
@Composable
fun AppTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val keyboard = remember { mutableStateOf(true) }
    CompositionLocalProvider(LocalUiStyle provides UiStyle.Windows, LocalKeyboardUsed provides keyboard) {
        Box(Modifier.fillMaxSize().trackKeyboard(keyboard)) { WindowsTheme(dark, content) }
    }
}
