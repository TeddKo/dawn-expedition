package dawn.desktop.system

/** 운영체제에 맡기는 기능. `Supported`가 false인 기능의 설정은 화면에서 숨김. */
interface SystemServices {
    val launchAtLoginSupported: Boolean
    val shortcutSupported: Boolean
    val notificationsSupported: Boolean

    /** 상태바 아이콘 옆에 숫자를 쓸 수 있는지 여부. */
    val statusTextSupported: Boolean

    /** 운영체제에 등록된 로그인 실행 상태. 알 수 없으면 null. 느릴 수 있어 화면 스레드 밖에서 호출. */
    fun launchAtLogin(): Boolean?

    /** 로그인할 때 실행의 등록과 해제. 실패하면 false. */
    fun setLaunchAtLogin(on: Boolean): Boolean

    /** 전역 단축키 교체. [keys]가 null이면 해제만 하고, 등록에 실패하면 false. */
    fun setShortcut(
        keys: String?,
        onPress: () -> Unit,
    ): Boolean

    /** 알림 권한 요청. [onResult]는 화면 스레드에서 호출. */
    fun requestNotificationPermission(onResult: (Boolean) -> Unit)

    /** 알림 보내기. 보내지 못하면 false. */
    fun notify(
        title: String,
        body: String,
    ): Boolean

    /** 화면 공유 여부. 알 수 없는 환경에서는 null. */
    fun isScreenShared(): Boolean?
}

/** 전역 단축키의 조합 키와 글자. */
internal data class Shortcut(
    val ctrl: Boolean,
    val alt: Boolean,
    val shift: Boolean,
    val letter: Char,
)

private val modifierNames = setOf("Ctrl", "Alt", "Shift")

/** `Ctrl+Alt+D` 모양의 설정값. 조합 키가 없거나 마지막이 영문 대문자 하나가 아니면 null. */
internal fun parseShortcut(keys: String): Shortcut? {
    val parts = keys.split('+')
    val modifiers = parts.dropLast(1)
    val letter = parts.last().singleOrNull()?.takeIf { it in 'A'..'Z' } ?: return null
    if (modifiers.isEmpty() || !modifierNames.containsAll(modifiers)) return null
    return Shortcut("Ctrl" in modifiers, "Alt" in modifiers, "Shift" in modifiers, letter)
}
