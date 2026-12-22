plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.multiplatform.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.detekt) apply false
}

// Análise estática (`./gradlew detekt`): o que já existia está no detekt-baseline.xml de cada módulo.
subprojects {
    apply(plugin = "dev.detekt")
    extensions.configure<dev.detekt.gradle.extensions.DetektExtension> {
        source.setFrom("src") // cobre os source sets do KMP, que o padrão não vê
        buildUponDefaultConfig.set(true)
        config.setFrom(rootProject.file("detekt.yml"))
        baseline.set(file("detekt-baseline.xml"))
    }
}
