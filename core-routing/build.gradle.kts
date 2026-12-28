import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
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
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Stadia key: local.properties `stadia.apiKey` (or `STADIA_API`), or the STADIA_API_KEY env var.
val stadiaApiKey: String? = rootProject.file("local.properties")
    .takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use(::load) }.let { p -> p.getProperty("stadia.apiKey") ?: p.getProperty("STADIA_API") } }
    ?: providers.environmentVariable("STADIA_API_KEY").orNull

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
    stadiaApiKey?.let { environment("STADIA_API_KEY", it) }
    systemProperty("wayfind.testdata", rootProject.file("testdata").absolutePath)
    // Live tests hit the network; never serve them from the build cache.
    outputs.upToDateWhen { false }
}
