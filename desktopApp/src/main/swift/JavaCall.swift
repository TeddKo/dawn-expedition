import Foundation

public typealias Env = UnsafeMutablePointer<JNIEnv?>

/// Kotlin을 부르는 동안만 지금 스레드를 Java에 붙임.
///
/// GCD는 작업 스레드를 바꿔 쓰므로 떼지 않으면 Java 스레드 객체가 쌓임. 이미 붙어 있던 스레드는 그대로 둠.
func withJava(_ vm: UnsafeMutablePointer<JavaVM?>, _ body: (Env, JNINativeInterface_) -> Void) {
    guard let invoke = vm.pointee?.pointee else { return }
    var raw: UnsafeMutableRawPointer?
    let detached = invoke.GetEnv(vm, &raw, JNI_VERSION_1_8) == JNI_EDETACHED
    if detached, invoke.AttachCurrentThreadAsDaemon(vm, &raw, nil) != JNI_OK { return }
    defer { if detached { _ = invoke.DetachCurrentThread(vm) } }
    guard let env = raw?.assumingMemoryBound(to: JNIEnv?.self), let jni = env.pointee?.pointee else { return }
    _ = jni.PushLocalFrame(env, 4)
    body(env, jni)
    if jni.ExceptionCheck(env) != 0 {
        jni.ExceptionDescribe(env)
        jni.ExceptionClear(env)
    }
    _ = jni.PopLocalFrame(env, nil)
}
