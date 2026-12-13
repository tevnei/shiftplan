import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.2.21" apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
    jacoco
}

group = "com.tevnei.shiftplan"
version = providers.gradleProperty("releaseVersion").getOrElse("0.1.0-SNAPSHOT")

allprojects {
    group = rootProject.group
    version = rootProject.version
    repositories { mavenCentral() }
}

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    apply(plugin = "io.gitlab.arturbosch.detekt")
    apply(plugin = "jacoco")

    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        jvmToolchain(21)
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }

    dependencies {
        "testImplementation"(platform("org.junit:junit-bom:5.10.0"))
        "testImplementation"("org.junit.jupiter:junit-jupiter")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        finalizedBy("jacocoTestReport")
    }

    tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
        jvmTarget = "21"
    }

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        toolVersion = "1.23.8"
        buildUponDefaultConfig = true
        allRules = false
        ignoreFailures = false
    }

    tasks.matching { it.name == "jacocoTestReport" }.configureEach {
        (this as JacocoReport).reports {
            html.required.set(true)
            xml.required.set(true)
            csv.required.set(false)
        }
    }

    tasks.matching { it.name == "check" }.configureEach { dependsOn("detekt") }
}

tasks.register("jacocoRootReport") {
    group = "verification"
    description = "Aggregates JaCoCo reports for all ShiftPlan modules."
    dependsOn(subprojects.map { "${it.path}:jacocoTestReport" })
}

// The root project has no JVM plugin, so it does not receive a `check` task
// automatically. Register an aggregate lifecycle task explicitly.
tasks.register("check") {
    group = "verification"
    description = "Runs verification and quality checks for all ShiftPlan modules."
    dependsOn(subprojects.map { "${it.path}:check" })
    dependsOn("jacocoRootReport")
}

// Give the root project the same clean/build entry points as the subprojects.
tasks.register("clean") {
    group = "build"
    description = "Cleans build outputs for all ShiftPlan modules."
    dependsOn(subprojects.map { "${it.path}:clean" })
}

tasks.register("build") {
    group = "build"
    description = "Builds and verifies all ShiftPlan modules."
    dependsOn(subprojects.map { "${it.path}:build" })
}
