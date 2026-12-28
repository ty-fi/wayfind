import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core-model"))

    testImplementation(project(":core-routing")) // Valhalla JSON parsing for golden tests
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("failed"); showStandardStreams = true }
    systemProperty("wayfind.testdata", rootProject.file("testdata").absolutePath)
    // ./gradlew :core-steps:test -PupdateGolden  rewrites testdata/expected/ instead of failing on diffs.
    systemProperty("wayfind.updateGolden", providers.gradleProperty("updateGolden").isPresent.toString())
    outputs.upToDateWhen { false }
}
