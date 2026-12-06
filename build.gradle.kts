import java.util.Properties

plugins {
    id("com.android.application") version "8.9.2" apply false
    id("org.jetbrains.kotlin.android") version "2.1.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.20" apply false
    id("com.google.devtools.ksp") version "2.1.20-2.0.1" apply false
}
// Optional ASCII build directory for Windows toolchains that do not support Unicode paths.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
localProperties.getProperty("suicun.buildRoot")?.let { outputRoot ->
    allprojects { layout.buildDirectory.set(file("$outputRoot/${project.name}")) }
}
