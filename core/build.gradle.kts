plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(
        libs.versions.jdk
            .get()
            .toInt(),
    )
    jvm()
    sourceSets {
        commonMain.dependencies {
            api(libs.serializationCore)
            implementation(libs.serializationJson)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

tasks.named<Test>("jvmTest") {
    inputs.dir(rootDir.resolve("assets"))
    filter.excludeTestsMatching("dawn.core.expedition.GrowthSimulator")
}

tasks.register<Test>("growthSim") {
    val jvmTest = tasks.named<Test>("jvmTest").get()
    testClassesDirs = jvmTest.testClassesDirs
    classpath = jvmTest.classpath
    filter.includeTestsMatching("dawn.core.expedition.GrowthSimulator")
    listOf("days", "seeds", "jobs", "tools").forEach { name ->
        providers.gradleProperty(name).orNull?.let { systemProperty(name, it) }
    }
    outputs.upToDateWhen { false }
}
