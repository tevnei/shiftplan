plugins {
    kotlin("jvm")
    application
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":domain"))
    implementation("io.ktor:ktor-server-core-jvm:3.2.3")
    implementation("io.ktor:ktor-server-netty-jvm:3.2.3")
    implementation("io.ktor:ktor-server-content-negotiation-jvm:3.2.3")
    implementation("io.ktor:ktor-server-status-pages-jvm:3.2.3")
    implementation("io.ktor:ktor-serialization-kotlinx-json-jvm:3.2.3")
    implementation("org.xerial:sqlite-jdbc:3.50.3.0")
    testImplementation("io.ktor:ktor-server-test-host-jvm:3.2.3")
    testImplementation("io.ktor:ktor-client-content-negotiation-jvm:3.2.3")
}

application { mainClass.set("com.tevnei.shiftplan.server.ApplicationKt") }
