package dawn.desktop

import dawn.desktop.system.SystemServices

/** 운영체제에 아무것도 등록하지 않고 부른 내용만 남기는 가짜. */
class FakeSystemServices(
    var succeeds: Boolean = true,
    var granted: Boolean = true,
    var shared: Boolean? = null,
    var loginState: Boolean? = null,
    override val launchAtLoginSupported: Boolean = true,
    override val shortcutSupported: Boolean = true,
    override val notificationsSupported: Boolean = true,
    override val statusTextSupported: Boolean = true,
    private val onLoginRead: () -> Unit = {},
) : SystemServices {
    val calls = mutableListOf<String>()

    override fun launchAtLogin(): Boolean? {
        val state = loginState
        onLoginRead()
        return state
    }

    override fun setLaunchAtLogin(on: Boolean): Boolean {
        calls += "login $on"
        return succeeds
    }

    override fun setShortcut(
        keys: String?,
        onPress: () -> Unit,
    ): Boolean {
        calls += "shortcut $keys"
        return succeeds
    }

    override fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        calls += "permission"
        onResult(granted)
    }

    override fun notify(
        title: String,
        body: String,
    ): Boolean {
        calls += "notify $title / $body"
        return succeeds
    }

    override fun isScreenShared(): Boolean? = shared
}
