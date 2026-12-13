plugins {
    kotlin("jvm")
    kotlin("plugin.serialization") version "2.2.21"
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation(kotlin("test"))
}
