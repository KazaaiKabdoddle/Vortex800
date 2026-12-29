# Vortex800 AGP 9 Gradle Sync Fix

## Changes made

- Removed the `kotlin-android` alias (`org.jetbrains.kotlin.android`) from `gradle/libs.versions.toml`.
- Removed the Kotlin Android plugin alias from the root `build.gradle.kts` and `app/build.gradle.kts`.
- Kept `org.jetbrains.kotlin.plugin.compose` and `org.jetbrains.kotlin.plugin.serialization` enabled.
- Removed the app-level `kotlin { compilerOptions { ... } }` block so JVM target selection follows `android.compileOptions` (`JavaVersion.VERSION_17`) as supported by AGP built-in Kotlin. No legacy `kotlinOptions` block was present.
- Removed `android.builtInKotlin=false` from `gradle.properties`, which had explicitly opted the project out of built-in Kotlin and contradicted the requested AGP 9 migration.
- Preserved AGP `9.3.1` and Gradle wrapper distribution `9.5.0`.

## Static checks

- TOML parsed successfully.
- Required plugins remain: Android application, Kotlin Compose compiler, Kotlin serialization.
- No `org.jetbrains.kotlin.android`, `kotlin-android`, `libs.plugins.kotlin.android`, `kotlinOptions`, `BaseExtension`, or `android.builtInKotlin=false` references remain in the project configuration/source tree.
- App JVM bytecode target remains Java 17 through `compileOptions`.
- Version identity remains `1.0.0` (`versionCode 4`) and application ID remains `com.vortex800.dash`.

## Verification boundary

A full Gradle sync/build was not run in this environment. These changes are statically validated; Android Studio should perform the definitive sync with Gradle 9.5.0, AGP 9.3.1, and a JDK 17 installation.
