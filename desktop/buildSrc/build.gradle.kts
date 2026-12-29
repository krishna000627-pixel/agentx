plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
    mavenCentral()
}

kotlin.sourceSets.named("main") {
    kotlin.srcDir("../../buildSrc/src/main/kotlin")
    kotlin.include("dev/agentx/build/GenerateStringsTask.kt", "dev/agentx/build/StrictJson.kt",
        "dev/agentx/build/ReleaseConfig.kt")
}
