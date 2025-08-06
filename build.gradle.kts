// File: build.gradle.kts (project root)
plugins {
    // Android Gradle plugin
    id("com.android.application") version "8.11.1" apply false

    // Kotlin Android plugin (2.x)
    id("org.jetbrains.kotlin.android")     version "2.1.10" apply false

    // NEW: Kotlin Compose Compiler plugin, required in Kotlin 2.0+
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.10" apply false
}

//tasks.register("clean", Delete::class) {
//    delete(rootProject.buildDir)
//}
