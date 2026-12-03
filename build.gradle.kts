import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKmpLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.ktor) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
}

val ktlintVersion = libs.versions.ktlint.get()
val detektConfig = rootProject.file("config/detekt/detekt.yml")

// detekt 1.23 is compiled against Kotlin 2.0.21. The Kotlin Gradle plugin aligns every
// org.jetbrains.kotlin dependency to the project's Kotlin version, which breaks detekt,
// so the detekt classpath is pinned back to the version it was built with.
val detektKotlinVersion = "2.0.21"

subprojects {
    plugins.withId("org.jetbrains.kotlin.multiplatform") { applyLint() }
    plugins.withId("org.jetbrains.kotlin.jvm") { applyLint() }
    plugins.withId("com.android.application") { applyLint() }
}

fun Project.applyLint() {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    apply(plugin = "io.gitlab.arturbosch.detekt")

    extensions.configure<KtlintExtension> {
        version.set(ktlintVersion)
        filter {
            exclude { it.file.path.contains("${File.separator}build${File.separator}") }
        }
    }

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(detektConfig)
        source.setFrom(fileTree("src") { include("**/*.kt", "**/*.kts") })
    }

    tasks.withType<Detekt>().configureEach {
        jvmTarget = "21"
    }

    configurations.matching { it.name == "detekt" }.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlin") useVersion(detektKotlinVersion)
        }
    }
}
