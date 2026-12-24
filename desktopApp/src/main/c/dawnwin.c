/* Windows 전역 단축키. JNI 이름은 dawn.desktop.system.WindowsHotKey와 일치. */
#include <jni.h>
#include <windows.h>

#define HOTKEY_ID 1

static JavaVM *vm;
static jclass target;
static jmethodID pressed;
static HANDLE thread;
static HANDLE ready;
static DWORD thread_id;
static UINT wanted_modifiers;
static UINT wanted_key;
static BOOL registered;

/* RegisterHotKey의 WM_HOTKEY는 등록한 스레드에만 오므로 등록부터 해제까지 한 스레드에서 처리. */
static DWORD WINAPI listen(LPVOID unused) {
    MSG message;
    JNIEnv *env;
    (void)unused;
    PeekMessageW(&message, NULL, WM_USER, WM_USER, PM_NOREMOVE);
    registered = RegisterHotKey(NULL, HOTKEY_ID, wanted_modifiers, wanted_key);
    SetEvent(ready);
    if (!registered) return 0;
    if ((*vm)->AttachCurrentThreadAsDaemon(vm, (void **)&env, NULL) == JNI_OK) {
        while (GetMessageW(&message, NULL, 0, 0) > 0) {
            if (message.message != WM_HOTKEY) continue;
            (*env)->CallStaticVoidMethod(env, target, pressed);
            if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        }
        (*vm)->DetachCurrentThread(vm);
    }
    UnregisterHotKey(NULL, HOTKEY_ID);
    return 0;
}

static void stop(void) {
    if (thread == NULL) return;
    PostThreadMessageW(thread_id, WM_QUIT, 0, 0);
    WaitForSingleObject(thread, INFINITE);
    CloseHandle(thread);
    thread = NULL;
}

JNIEXPORT jboolean JNICALL Java_dawn_desktop_system_WindowsHotKey_register(
    JNIEnv *env, jobject self, jint modifiers, jint key) {
    stop();
    if (target == NULL) {
        jclass type = (*env)->GetObjectClass(env, self);
        (*env)->GetJavaVM(env, &vm);
        pressed = (*env)->GetStaticMethodID(env, type, "onHotKey", "()V");
        if (pressed == NULL) return JNI_FALSE;
        target = (*env)->NewGlobalRef(env, type);
    }
    if (ready == NULL) ready = CreateEventW(NULL, FALSE, FALSE, NULL);
    wanted_modifiers = (UINT)modifiers;
    wanted_key = (UINT)key;
    registered = FALSE;
    thread = CreateThread(NULL, 0, listen, NULL, 0, &thread_id);
    if (thread == NULL) return JNI_FALSE;
    WaitForSingleObject(ready, INFINITE);
    if (!registered) stop();
    return registered ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_dawn_desktop_system_WindowsHotKey_unregister(JNIEnv *env, jobject self) {
    (void)env;
    (void)self;
    stop();
}
