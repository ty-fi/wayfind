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

val testSourceSet = sourceSets.test.get()

tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
    }
    stadiaApiKey?.let { environment("STADIA_API_KEY", it) }
    systemProperty("wayfind.testdata", rootProject.file("testdata").absolutePath)
    // Network tests; never treat them as up to date.
    outputs.upToDateWhen { false }
}

// Offline tests only. Network tests cost Stadia credits, so they have their own tasks.
tasks.test {
    useJUnitPlatform { excludeTags("live", "corpus") }
}

// M0 smoke test: ./gradlew :core-routing:liveTest  (~20 credits)
tasks.register<Test>("liveTest") {
    description = "Fetches one real route from Stadia and prints its raw maneuvers."
    testClassesDirs = testSourceSet.output.classesDirs
    classpath = testSourceSet.runtimeClasspath
    useJUnitPlatform { includeTags("live") }
}

// Corpus: ./gradlew :core-routing:fetchCorpus  (~20 credits per route not yet in testdata/routes/)
tasks.register<Test>("fetchCorpus") {
    description = "Fetches every route in testdata/corpus.tsv that isn't saved yet."
    testClassesDirs = testSourceSet.output.classesDirs
    classpath = testSourceSet.runtimeClasspath
    useJUnitPlatform { includeTags("corpus") }
}
