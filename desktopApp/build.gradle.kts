import org.gradle.internal.os.OperatingSystem
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.ByteArrayOutputStream

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeMultiplatform)
}

kotlin {
    jvmToolchain(
        libs.versions.jdk
            .get()
            .toInt(),
    )
}

sourceSets.main {
    resources.srcDir(rootDir.resolve("assets"))
}

dependencies {
    implementation(project(":core"))
    implementation(libs.composeFoundation)
    implementation(libs.composeUi)
    implementation(libs.coroutinesCore)
    implementation(libs.serializationJson)
    testImplementation(kotlin("test"))
}

val jdkHome =
    javaToolchains
        .launcherFor(java.toolchain)
        .map { it.metadata.installationPath.asFile.path }
val popupResources = layout.buildDirectory.dir("popupResources")

/** SwiftUI 팝업과 상태바 라이브러리. Xcode가 있는 macOS에서만 빌드. */
val buildMacPopup =
    tasks.register<Exec>("buildMacPopup") {
        val isMac = OperatingSystem.current().isMacOsX
        onlyIf { isMac }
        val sources =
            layout.projectDirectory
                .dir("src/main/swift")
                .asFileTree
                .matching { include("*.swift") }
        val library = popupResources.map { it.file("macos/libdawnpopup.dylib") }
        inputs.files(sources).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(library)
        val architecture = if (System.getProperty("os.arch") == "aarch64") "arm64" else "x86_64"
        commandLine(
            "xcrun",
            "swiftc",
            "-parse-as-library",
            "-emit-library",
            "-O",
            "-swift-version",
            "5",
            "-module-name",
            "DawnPopup",
            "-target",
            "$architecture-apple-macosx14.0",
            "-import-objc-header",
            "${jdkHome.get()}/include/jni.h",
            "-I",
            "${jdkHome.get()}/include/darwin",
            "-o",
            library.get().asFile.path,
        )
        args(sources.files.sorted())
    }

/**
 * 새 버전 확인 주소. 릴리스 워크플로만 GitHub를, 시험할 때는 이 컴퓨터의 서버를 지정. 없으면 앱이 확인하지 않음.
 *
 * 시험 방법(macOS arm64). 빈 폴더 `$d`에 가짜 릴리스를 만들어 서버를 켠 뒤, 빌드한 앱을 실행.
 * ```
 * mkdir $d/download && cp <dmg> $d/download/DawnExpedition-1.0.1-macos-arm64.dmg
 * (cd $d/download && shasum -a 256 *.dmg > SHA256SUMS.txt)
 * u=http://127.0.0.1:8000/download
 * printf '{"tag_name":"v1.0.1","assets":[{"name":"%s","browser_download_url":"%s/%s"},{"name":"%s","browser_download_url":"%s/%s"}]}' \
 *   DawnExpedition-1.0.1-macos-arm64.dmg $u DawnExpedition-1.0.1-macos-arm64.dmg SHA256SUMS.txt $u SHA256SUMS.txt > $d/latest
 * python3 -m http.server 8000 --bind 127.0.0.1 -d $d
 * ./gradlew :desktopApp:createDistributable -PupdateServer=http://127.0.0.1:8000
 * ```
 * 하루에 한 번만 물으므로 다시 시험할 때는 앱 폴더의 `update.json`을 지움.
 */
val update =
    if (providers.gradleProperty("releaseBuild").orNull == "true") {
        "github"
    } else {
        providers.gradleProperty("updateServer").orNull
    }

compose.desktop {
    application {
        mainClass = "dawn.desktop.MainKt"
        jvmArgs +=
            listOf(
                "-Xms16m",
                "-Xmx128m",
                "-XX:+UseSerialGC",
                "-XX:MinHeapFreeRatio=10",
                "-XX:MaxHeapFreeRatio=20",
                "-XX:TieredStopAtLevel=1",
            )
        if (update != null) jvmArgs += "-Ddawn.update=$update"
        javaHome = jdkHome.get()
        nativeDistributions {
            // dmg는 아래 packageDmg가 만듦.
            targetFormats(TargetFormat.Msi)
            packageName = "DawnExpedition"
            // 릴리스 워크플로가 태그의 버전을 전달.
            packageVersion = providers.gradleProperty("appVersion").getOrElse("1.0.0")
            appResourcesRootDir.set(popupResources)
            windows {
                perUserInstall = true
                menu = true
                menuGroup = "DawnExpedition"
                // 새 버전이 옛 버전을 바꾸는 기준. 첫 배포 뒤에는 바꾸지 않음.
                upgradeUuid = "6f0b7c1e-3a52-4d8e-9a57-2c4f1b9d7e30"
            }
            macOS {
                bundleID = "dawn.expedition.desktop"
                infoPlist {
                    extraKeysRawXml = "<key>LSUIElement</key><true/>"
                }
            }
        }
    }
}

interface Commands {
    @get:Inject
    val operations: ExecOperations
}

/** Windows 전역 단축키 라이브러리. MSVC나 gcc가 없거나 빌드에 실패하면 단축키만 미지원이며, CI에서는 빌드 실패. */
val buildWindowsHotKey =
    tasks.register("buildWindowsHotKey") {
        val isWindows = OperatingSystem.current().isWindows
        onlyIf { isWindows }
        val source = layout.projectDirectory.file("src/main/c/dawnwin.c")
        val library = popupResources.map { it.file("windows/dawnwin.dll") }
        inputs.file(source).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(library)
        val folder = temporaryDir
        val jdk = jdkHome
        val commands = objects.newInstance<Commands>().operations
        outputs.upToDateWhen { library.get().asFile.isFile }
        doLast {
            try {
                val input = source.asFile.path
                val output = library.get().asFile.path
                val headers = listOf("include", "include/win32").map { File(jdk.get(), it).path }
                val vswhere =
                    File(System.getenv("ProgramFiles(x86)").orEmpty(), "Microsoft Visual Studio/Installer/vswhere.exe")
                val studio = ByteArrayOutputStream()
                if (vswhere.isFile) {
                    commands.exec {
                        commandLine(
                            vswhere.path,
                            "-latest",
                            "-products",
                            "*",
                            "-requires",
                            "Microsoft.VisualStudio.Component.VC.Tools.x86.x64",
                            "-property",
                            "installationPath",
                        )
                        standardOutput = studio
                    }
                }
                val vcvars = File(studio.toString().trim(), "VC/Auxiliary/Build/vcvars64.bat")
                val gcc =
                    System
                        .getenv("PATH")
                        .orEmpty()
                        .split(File.pathSeparator)
                        .map { File(it, "gcc.exe") }
                        .firstOrNull { it.isFile }
                if (vcvars.isFile) {
                    val includes = headers.joinToString(" ") { "/I\"$it\"" }
                    val script = folder.resolve("build.bat")
                    script.writeText(
                        "@chcp 65001 >nul\r\n" +
                            "@call \"${vcvars.path}\" >nul\r\n" +
                            "@cl /nologo /LD /O2 /MT /utf-8 $includes \"$input\" user32.lib " +
                            "/Fo\"${folder.resolve("dawnwin.obj").path}\" /Fe\"$output\" " +
                            "/link /IMPLIB:\"${folder.resolve("dawnwin.lib").path}\"\r\n",
                    )
                    commands.exec { commandLine("cmd", "/c", script.path) }
                } else if (gcc != null) {
                    val includes = headers.map { "-I$it" }
                    commands.exec {
                        commandLine(
                            listOf(gcc.path, "-shared", "-O2", "-static-libgcc") + includes +
                                listOf(input, "-o", output, "-luser32"),
                        )
                    }
                } else {
                    error("MSVC와 gcc가 없음")
                }
            } catch (error: Exception) {
                library.get().asFile.delete()
                if (!System.getenv("CI").isNullOrEmpty()) {
                    throw GradleException("전역 단축키 라이브러리를 만들지 못함", error)
                }
                logger.warn("전역 단축키 라이브러리를 만들지 못함: ${error.message}")
            }
        }
    }

/** 설치한 앱에 함께 두는 라이선스. Java 런타임의 것은 `runtime`의 `legal` 폴더에 있음. */
val copyLicenses =
    tasks.register<Copy>("copyLicenses") {
        from(rootDir) { include("LICENSE", "NOTICE", "THIRD-PARTY-NOTICES.txt") }
        into(popupResources.map { it.dir("common/licenses") })
    }

tasks.matching { it.name == "prepareAppResources" }.configureEach {
    dependsOn(buildMacPopup, buildWindowsHotKey, copyLicenses)
}

// 실행 파일에 지금 macOS SDK 버전을 표시하고 다시 서명.
// Intel의 jpackage는 서명하지 않으므로 안의 파일까지 먼저 서명.
// macOS가 이 표시를 보고 단추, 스위치, 목록의 Liquid Glass 모양을 정하는데 jpackage의 실행 파일에는 옛 버전이 적혀 있음.
// shortcut: 임시 서명만 지원, Developer ID로 배포할 때 서명 인증서를 받도록 변경.
tasks.matching { it.name == "createDistributable" }.configureEach {
    val isMac = OperatingSystem.current().isMacOsX
    val app = layout.buildDirectory.dir("compose/binaries/main/app/DawnExpedition.app")
    val folder = temporaryDir
    val commands = objects.newInstance<Commands>().operations
    val allowed = listOf("allow-jit", "allow-unsigned-executable-memory", "disable-library-validation")
    doLast {
        if (!isMac) return@doLast
        val root = app.get().asFile
        val launcher = root.resolve("Contents/MacOS/DawnExpedition")
        val marked = folder.resolve("DawnExpedition")
        val entitlements = folder.resolve("entitlements.plist")
        entitlements.writeText(
            allowed.joinToString("", "<plist version=\"1.0\"><dict>", "</dict></plist>") {
                "<key>com.apple.security.cs.$it</key><true/>"
            },
        )
        val script =
            """
            set -e
            codesign --verify "$1" 2>/dev/null || codesign --force --deep --sign - "$1"
            vtool -set-build-version macos 11.0 "$(xcrun --sdk macosx --show-sdk-version)" -replace -output "$4" "$2"
            cp "$4" "$2"
            codesign --force --options runtime --entitlements "$3" --sign - "$1"
            codesign --verify --deep --strict "$1"
            """.trimIndent()
        commands.exec { commandLine("sh", "-c", script, "sh", root, launcher, entitlements, marked) }
    }
}

// jpackage의 dmg는 Finder 스크립트로 꾸며 화면 없는 곳에서 Applications 바로가기가 빠지므로 직접 만듦.
// ditto는 createDistributable이 한 서명을 그대로 옮김.
val packageDmg =
    tasks.register<Exec>("packageDmg") {
        val isMac = OperatingSystem.current().isMacOsX
        onlyIf { isMac }
        dependsOn("createDistributable")
        val app = layout.buildDirectory.dir("compose/binaries/main/app/DawnExpedition.app")
        val version = providers.gradleProperty("appVersion").getOrElse("1.0.0")
        val dmg = layout.buildDirectory.file("compose/binaries/main/dmg/DawnExpedition-$version.dmg")
        inputs.dir(app)
        outputs.file(dmg)
        val script =
            """
            set -e
            rm -rf "$2" "$3"
            mkdir -p "$2" "$(dirname "$3")"
            ditto "$1" "$2/DawnExpedition.app"
            ln -s /Applications "$2/Applications"
            hdiutil create -volname DawnExpedition -srcfolder "$2" -fs HFS+ -format UDZO "$3"
            """.trimIndent()
        commandLine(
            "sh",
            "-c",
            script,
            "sh",
            app.get().asFile,
            temporaryDir.resolve("volume"),
            dmg.get().asFile,
        )
    }

tasks.matching { it.name == "packageDistributionForCurrentOS" }.configureEach { dependsOn(packageDmg) }

/** 실행에 쓰는 외부 라이브러리의 좌표와 jar. */
val writeRuntimeDependencies =
    tasks.register("writeRuntimeDependencies") {
        val lines =
            configurations.runtimeClasspath.flatMap { classpath ->
                classpath.incoming.artifacts.resolvedArtifacts.map { artifacts ->
                    artifacts
                        .mapNotNull { artifact ->
                            (artifact.id.componentIdentifier as? ModuleComponentIdentifier)
                                ?.let { "${it.group}:${it.module}:${it.version}\t${artifact.file.path}" }
                        }.sorted()
                }
            }
        val list = layout.buildDirectory.file("runtime-dependencies.txt")
        inputs.property("lines", lines)
        outputs.file(list)
        doLast { list.get().asFile.writeText(lines.get().joinToString("") { "$it\n" }) }
    }

/** 의존성에 맞는 THIRD-PARTY-NOTICES.txt를 확인(`checkNotices`)하거나 다시 씀(`writeNotices`). */
fun noticesTask(
    name: String,
    vararg options: String,
) = tasks.register<Exec>(name) {
    dependsOn(writeRuntimeDependencies)
    val python = if (OperatingSystem.current().isWindows) "python" else "python3"
    commandLine(
        listOf(
            python,
            rootDir.resolve("tools/notices.py").path,
            layout.buildDirectory
                .file("runtime-dependencies.txt")
                .get()
                .asFile.path,
        ) + options,
    )
}

noticesTask("writeNotices", "--write")
val checkNotices = noticesTask("checkNotices")
tasks.check { dependsOn(checkNotices) }

tasks.processResources {
    from(rootDir.resolve("tools")) { include("statusline_bridge.*") }
}

tasks.test {
    systemProperty("java.awt.headless", "true")
    systemProperty("user.language", "ko")
    systemProperty("user.country", "KR")
    systemProperty("recordGoldens", providers.gradleProperty("recordGoldens").isPresent)
}
