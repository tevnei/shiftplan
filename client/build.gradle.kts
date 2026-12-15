plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":shared"))
    implementation("com.github.ajalt.clikt:clikt:5.0.3")
    implementation("io.ktor:ktor-client-core-jvm:3.2.3")
    implementation("io.ktor:ktor-client-cio-jvm:3.2.3")
    implementation("io.ktor:ktor-client-content-negotiation-jvm:3.2.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:3.2.3")
    // Keep Ktor's SLF4J provider warnings out of CLI diagnostics.
    runtimeOnly("org.slf4j:slf4j-nop:2.0.17")
}

application { mainClass.set("com.tevnei.shiftplan.client.ShiftPlanKt") }
