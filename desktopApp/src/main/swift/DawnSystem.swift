import AppKit
import Carbon.HIToolbox
import ServiceManagement
import UserNotifications

// MARK: - Kotlin 호출 (dawn.desktop.system.MacSystem)

/// AppKit 스레드가 Kotlin을 기다리다 서로 멈추지 않도록 따로 둔 줄에서 부르는 Kotlin 함수.
private enum SystemBridge {
    private static let queue = DispatchQueue(label: "dawn.system.events")
    nonisolated(unsafe) private static var vm: UnsafeMutablePointer<JavaVM?>?
    nonisolated(unsafe) private static var target: jclass?

    static func connect(_ env: Env, _ object: jobject) {
        guard target == nil, let jni = env.pointee?.pointee else { return }
        _ = jni.GetJavaVM(env, &vm)
        target = jni.NewGlobalRef(env, jni.GetObjectClass(env, object))
    }

    static func tray(_ action: Int) { call("onTray", "(I)V", [jvalue(i: jint(action))]) }
    static func dark(_ dark: Bool) { call("onDark", "(Z)V", [jvalue(z: jboolean(dark ? 1 : 0))]) }
    static func visible(_ visible: Bool) { call("onVisible", "(Z)V", [jvalue(z: jboolean(visible ? 1 : 0))]) }
    static func hotKey() { call("onHotKey", "()V", []) }
    static func permission(_ granted: Bool) { call("onPermission", "(Z)V", [jvalue(z: jboolean(granted ? 1 : 0))]) }

    private static func call(_ name: String, _ signature: String, _ arguments: [jvalue]) {
        queue.async {
            guard let vm, let target else { return }
            withJava(vm) { env, jni in
                let method = jni.GetStaticMethodID(env, target, name, signature)
                jni.CallStaticVoidMethodA(env, target, method, arguments)
            }
        }
    }
}

private func data(_ env: Env, _ array: jbyteArray) -> Data {
    guard let jni = env.pointee?.pointee else { return Data() }
    let count = jni.GetArrayLength(env, array)
    var data = Data(count: Int(count))
    data.withUnsafeMutableBytes { bytes in
        jni.GetByteArrayRegion(env, array, 0, count, bytes.bindMemory(to: jbyte.self).baseAddress)
    }
    return data
}

private func string(_ env: Env, _ array: jbyteArray) -> String { String(decoding: data(env, array), as: UTF8.self) }

private final class Answer: @unchecked Sendable {
    var value = false
    let done = DispatchSemaphore(value: 0)

    /// 제한 시간 안에 답이 없으면 false.
    func wait(until deadline: DispatchTime) -> Bool { done.wait(timeout: deadline) == .success && value }
}

/// AppKit 스레드에서 실행한 결과. AppKit 스레드가 Java를 기다리는 중이어도 영원히 멈추지 않도록 시간 제한.
private func onMain(_ work: @escaping @MainActor @Sendable () -> Bool) -> Bool {
    if Thread.isMainThread { return MainActor.assumeIsolated(work) }
    let answer = Answer()
    DispatchQueue.main.async {
        answer.value = MainActor.assumeIsolated(work)
        answer.done.signal()
    }
    return answer.wait(until: .now() + 2)
}

// MARK: - 상태바

/// 상태 항목 위에 얹는 그림 한 장. 누르기는 아래 버튼으로 통과.
private final class Picture: NSView {
    init() {
        super.init(frame: .zero)
        let layer = CALayer()
        layer.magnificationFilter = .nearest
        layer.minificationFilter = .nearest
        layer.actions = ["contents": NSNull()]
        self.layer = layer
        wantsLayer = true
        autoresizingMask = [.minXMargin, .maxXMargin, .minYMargin, .maxYMargin]
    }

    required init?(coder: NSCoder) { nil }

    override func hitTest(_ point: NSPoint) -> NSView? { nil }

    func center(_ size: NSSize, in host: NSView) {
        frame = NSRect(
            x: (host.bounds.width - size.width) / 2,
            y: (host.bounds.height - size.height) / 2,
            width: size.width,
            height: size.height
        )
    }
}

/// 버튼 그림을 바꾸면 AppKit이 화면마다 있는 복제 항목을 모두 다시 찍어 한 장에 10ms 안팎이 듦.
/// 버튼에는 자리만 잡는 빈 그림을 두고, 버튼과 복제 항목마다 얹은 [Picture]의 레이어 내용만 교체.
@MainActor
private final class StatusItem: NSObject {
    static var current: StatusItem?

    private let item = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
    private let menu = NSMenu()
    private var appearance: NSKeyValueObservation?
    /// 비공개 클래스. 없으면 버튼 그림을 바꾸는 느린 방식.
    private static let replicant: AnyClass? = NSClassFromString("NSStatusItemReplicantView")
    private var pictures: [Picture] = []
    private var frame: CGImage?
    private var size = NSSize.zero
    private var finder: Timer?
    private var pending: DispatchWorkItem?
    /// 그림을 못 얹은 복제 항목이 있어 버튼 그림으로 그리는 중.
    private var short = false

    init(_ titles: [String]) {
        super.init()
        for (index, title) in titles.enumerated() {
            let entry = NSMenuItem(title: title, action: #selector(choose(_:)), keyEquivalent: "")
            entry.target = self
            entry.tag = index + 1
            menu.addItem(entry)
        }
        guard let button = item.button else { return }
        button.target = self
        button.action = #selector(click)
        button.sendAction(on: [.leftMouseUp, .rightMouseUp])
        // 화면이 잠든 동안 그림 시계를 멈춤. 켤 때 이미 잠들어 있으면 알림이 없어 먼저 확인.
        let workspace = NSWorkspace.shared.notificationCenter
        for name in [NSWorkspace.screensDidSleepNotification, NSWorkspace.screensDidWakeNotification] {
            workspace.addObserver(self, selector: #selector(screens(_:)), name: name, object: nil)
        }
        if CGDisplayIsAsleep(CGMainDisplayID()) != 0 { SystemBridge.visible(false) }
        appearance = button.observe(\.effectiveAppearance, options: [.initial]) { button, _ in
            MainActor.assumeIsolated {
                SystemBridge.dark(button.effectiveAppearance.bestMatch(from: [.aqua, .darkAqua]) == .darkAqua)
            }
        }
    }

    @objc private func screens(_ notification: Notification) {
        SystemBridge.visible(notification.name == NSWorkspace.screensDidWakeNotification)
    }

    /// 메뉴 막대 높이에 맞추고 가로세로 비율은 유지.
    func show(_ image: CGImage) {
        guard let button = item.button else { return }
        let height = min(NSStatusBar.system.thickness - 4, 18)
        let next = NSSize(width: height * CGFloat(image.width) / CGFloat(image.height), height: height)
        guard StatusItem.replicant != nil else { return button.image = NSImage(cgImage: image, size: next) }
        frame = image
        if next != size {
            size = next
            button.image = NSImage(size: next)
            for picture in pictures { picture.superview.map { picture.center(next, in: $0) } }
            changed()
        }
        if short { button.image = NSImage(cgImage: image, size: next) }
        for picture in pictures { picture.layer?.contents = image }
        if finder == nil { watch() }
    }

    /// 화면이나 작업 공간이 늘면 AppKit이 복제 항목을 새로 만들므로 그 알림에 맞춰 확인.
    /// 알림 없이 생기는 경우에 대비한 느린 타이머 병행.
    private func watch() {
        let center = NotificationCenter.default
        for name in [NSApplication.didChangeScreenParametersNotification, NSWindow.didChangeScreenNotification] {
            center.addObserver(self, selector: #selector(changed), name: name, object: nil)
        }
        NSWorkspace.shared.notificationCenter.addObserver(
            self, selector: #selector(changed), name: NSWorkspace.activeSpaceDidChangeNotification, object: nil
        )
        let timer = Timer(timeInterval: 30, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.check() }
        }
        timer.tolerance = 10
        RunLoop.main.add(timer, forMode: .common)
        finder = timer
    }

    /// 바로 그림을 얹고, 복제 항목은 알림보다 늦게 생길 수 있어 1초 뒤에 다시 확인.
    @objc private func changed() {
        attach()
        pending?.cancel()
        let work = DispatchWorkItem { [weak self] in MainActor.assumeIsolated { self?.check() } }
        pending = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 1, execute: work)
    }

    /// 상태바 창이나 화면보다 얹은 그림이 적으면 빈 항목이 남지 않게 버튼 그림 방식으로 전환.
    private func check() {
        // 깨어남 알림을 놓쳐도 그림이 계속 멈춰 있지 않게 다시 확인.
        SystemBridge.visible(CGDisplayIsAsleep(CGMainDisplayID()) == 0)
        attach()
        let windows = NSApp.windows.filter { $0.isVisible && $0.className == "NSStatusBarWindow" }.count
        let screens = NSScreen.screensHaveSeparateSpaces ? NSScreen.screens.count : 1
        let next = pictures.count < max(windows, screens)
        guard next != short, let button = item.button, let frame else { return }
        short = next
        pictures.forEach { $0.isHidden = next }
        button.image = next ? NSImage(cgImage: frame, size: size) : NSImage(size: size)
    }

    /// 아직 그림이 없는 버튼과 복제 항목에 그림 추가.
    private func attach() {
        pictures.removeAll { $0.window == nil }
        for window in NSApp.windows {
            guard let host = window.contentView.flatMap(host),
                  !pictures.contains(where: { $0.superview === host }) else { continue }
            let picture = Picture()
            picture.center(size, in: host)
            picture.layer?.contents = frame
            picture.isHidden = short
            host.addSubview(picture)
            pictures.append(picture)
        }
    }

    private func host(_ view: NSView) -> NSView? {
        if view === item.button || StatusItem.replicant.map({ view.isKind(of: $0) }) == true { return view }
        return view.subviews.lazy.compactMap(host).first
    }

    func tooltip(_ text: String) { item.button?.toolTip = text }

    func rename(_ titles: [String]) {
        for (entry, title) in zip(menu.items, titles) { entry.title = title }
    }

    func remove() {
        appearance = nil
        finder?.invalidate()
        pending?.cancel()
        NotificationCenter.default.removeObserver(self)
        NSWorkspace.shared.notificationCenter.removeObserver(self)
        pictures.forEach { $0.removeFromSuperview() }
        pictures = []
        NSStatusBar.system.removeStatusItem(item)
    }

    @objc private func click() {
        let event = NSApp.currentEvent
        guard event?.type == .rightMouseUp || event?.modifierFlags.contains(.control) == true else {
            return SystemBridge.tray(0)
        }
        item.menu = menu
        item.button?.performClick(nil)
        item.menu = nil
    }

    @objc private func choose(_ sender: NSMenuItem) { SystemBridge.tray(sender.tag) }
}

@_cdecl("Java_dawn_desktop_system_MacSystem_statusCreate")
public func statusCreate(_ env: Env, _ object: jobject, _ menu: jbyteArray) {
    SystemBridge.connect(env, object)
    let titles = string(env, menu).components(separatedBy: "\n")
    DispatchQueue.main.async {
        StatusItem.current?.remove()
        StatusItem.current = StatusItem(titles)
    }
}

@_cdecl("Java_dawn_desktop_system_MacSystem_statusMenu")
public func statusMenu(_ env: Env, _ object: jobject, _ menu: jbyteArray) {
    let titles = string(env, menu).components(separatedBy: "\n")
    DispatchQueue.main.async { StatusItem.current?.rename(titles) }
}

@_cdecl("Java_dawn_desktop_system_MacSystem_statusImage")
public func statusImage(_ env: Env, _ object: jobject, _ rgba: jbyteArray, _ width: jint, _ height: jint) {
    var pixels = data(env, rgba)
    // Core Animation이 그대로 쓰는 모양(알파를 곱한 BGRA). 다른 모양이면 프레임마다 색 변환을 거침.
    pixels.withUnsafeMutableBytes { buffer in
        let bytes = buffer.bindMemory(to: UInt8.self)
        for at in stride(from: 0, to: bytes.count - 3, by: 4) {
            let alpha = Int(bytes[at + 3])
            let red = bytes[at]
            bytes[at] = UInt8((Int(bytes[at + 2]) * alpha + 127) / 255)
            bytes[at + 1] = UInt8((Int(bytes[at + 1]) * alpha + 127) / 255)
            bytes[at + 2] = UInt8((Int(red) * alpha + 127) / 255)
        }
    }
    guard pixels.count == Int(width) * Int(height) * 4,
          let provider = CGDataProvider(data: pixels as CFData),
          let space = CGColorSpace(name: CGColorSpace.sRGB),
          let image = CGImage(
              width: Int(width),
              height: Int(height),
              bitsPerComponent: 8,
              bitsPerPixel: 32,
              bytesPerRow: Int(width) * 4,
              space: space,
              bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedFirst.rawValue)
                  .union(.byteOrder32Little),
              provider: provider,
              decode: nil,
              shouldInterpolate: false,
              intent: .defaultIntent
          ) else { return }
    DispatchQueue.main.async { StatusItem.current?.show(image) }
}

@_cdecl("Java_dawn_desktop_system_MacSystem_statusTooltip")
public func statusTooltip(_ env: Env, _ object: jobject, _ text: jbyteArray) {
    let value = string(env, text)
    DispatchQueue.main.async { StatusItem.current?.tooltip(value) }
}

@_cdecl("Java_dawn_desktop_system_MacSystem_statusRemove")
public func statusRemove(_ env: Env, _ object: jobject) {
    DispatchQueue.main.async {
        StatusItem.current?.remove()
        StatusItem.current = nil
    }
}

// MARK: - 로그인 항목

private var bundled: Bool { Bundle.main.bundleIdentifier != nil && Bundle.main.bundlePath.hasSuffix(".app") }

@_cdecl("Java_dawn_desktop_system_MacSystem_bundled")
public func isBundled(_ env: Env, _ object: jobject) -> jboolean { jboolean(bundled ? 1 : 0) }

@_cdecl("Java_dawn_desktop_system_MacSystem_loginEnabled")
public func loginEnabled(_ env: Env, _ object: jobject) -> jboolean {
    jboolean(SMAppService.mainApp.status == .enabled ? 1 : 0)
}

/// 앱 자체를 로그인 항목으로 등록. 사용자가 시스템 설정에서 꺼 두었으면 실패.
@_cdecl("Java_dawn_desktop_system_MacSystem_setLogin")
public func setLogin(_ env: Env, _ object: jobject, _ on: jboolean) -> jboolean {
    let service = SMAppService.mainApp
    do {
        if on != 0 {
            if service.status != .enabled { try service.register() }
            return jboolean(service.status == .enabled ? 1 : 0)
        }
        if service.status == .enabled || service.status == .requiresApproval { try service.unregister() }
        return 1
    } catch {
        NSLog("새벽 원정대 로그인 항목을 바꾸지 못함: %@", String(describing: error))
        return 0
    }
}

// MARK: - 전역 단축키

@MainActor
private enum HotKey {
    private static var registered: EventHotKeyRef?
    private static var listening = false

    static func set(_ code: Int, _ modifiers: Int) -> Bool {
        if let registered { UnregisterEventHotKey(registered) }
        registered = nil
        if code < 0 { return true }
        if !listening {
            var spec = EventTypeSpec(eventClass: OSType(kEventClassKeyboard), eventKind: UInt32(kEventHotKeyPressed))
            let pressed: EventHandlerUPP = { _, _, _ in
                SystemBridge.hotKey()
                return noErr
            }
            listening = InstallEventHandler(GetApplicationEventTarget(), pressed, 1, &spec, nil, nil) == noErr
        }
        let id = EventHotKeyID(signature: 0x4441_574E, id: 1)
        let status = RegisterEventHotKey(
            UInt32(code), UInt32(modifiers), id, GetApplicationEventTarget(), 0, &registered
        )
        return listening && status == noErr
    }
}

/// 등록이 실패하거나 제한 시간을 넘기면 해제를 뒤이어 예약. 늦게 실행된 등록이 남지 않게 하는 순서.
@_cdecl("Java_dawn_desktop_system_MacSystem_setHotKey")
public func setHotKey(_ env: Env, _ object: jobject, _ code: jint, _ modifiers: jint) -> jboolean {
    SystemBridge.connect(env, object)
    let done = onMain { HotKey.set(Int(code), Int(modifiers)) }
    if !done { DispatchQueue.main.async { MainActor.assumeIsolated { _ = HotKey.set(-1, 0) } } }
    return jboolean(done ? 1 : 0)
}

// MARK: - 알림

/// 앱이 앞에 있어도 알림을 띄우는 대리자.
private final class Presenter: NSObject, UNUserNotificationCenterDelegate, @unchecked Sendable {
    static let shared = Presenter()

    static var center: UNUserNotificationCenter {
        let center = UNUserNotificationCenter.current()
        center.delegate = shared
        return center
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .list, .sound])
    }
}

@_cdecl("Java_dawn_desktop_system_MacSystem_requestPermission")
public func requestPermission(_ env: Env, _ object: jobject) {
    SystemBridge.connect(env, object)
    guard bundled else { return SystemBridge.permission(false) }
    Presenter.center.requestAuthorization(options: [.alert, .sound]) { granted, _ in
        SystemBridge.permission(granted)
    }
}

/// 화면 스레드 밖에서 부르며 결과를 30초까지 기다림. 넘기면 실패로 보며 뒤늦게 뜬 알림은 한 번 더 보낼 수 있음.
@_cdecl("Java_dawn_desktop_system_MacSystem_send")
public func send(_ env: Env, _ object: jobject, _ title: jbyteArray, _ body: jbyteArray) -> jboolean {
    guard bundled else { return 0 }
    let content = UNMutableNotificationContent()
    content.title = string(env, title)
    content.body = string(env, body)
    content.sound = .default
    let request = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil)
    let answer = Answer()
    let center = Presenter.center
    center.getNotificationSettings { settings in
        guard settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional else {
            answer.done.signal()
            return
        }
        center.add(request) { error in
            answer.value = error == nil
            answer.done.signal()
        }
    }
    return jboolean(answer.wait(until: .now() + 30) ? 1 : 0)
}
