// Radika konstrudusiero. La novaj KMP-moduloj uzas la plugins()-blokon kaj la
// versikatalogon (gradle/libs.versions.toml); la malnovaj moduloj en malnova/ havas
// siajn proprajn Groovy-build.gradle kaj restas inkluzivitaj nur por lokaj konstruoj
// de la historia kodo (vidu settings.gradle.kts).

plugins {
    // Malnova apo
    id("com.android.application") version "9.5.3" apply false

    // Nova KMP-apo
    id("org.jetbrains.kotlin.multiplatform") version "2.4.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.compose") version "1.12.2" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("com.android.library") version "9.5.3" apply false
    id("io.sentry.kotlin.multiplatform.gradle") version "0.28.0" apply false
    id("io.sentry.jvm.gradle") version "6.28.0" apply false
}

allprojects {
    repositories {
        google()
        mavenCentral()
    }
}
