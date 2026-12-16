plugins {
    kotlin("jvm")
    application
}

dependencies {
    runtimeOnly("org.slf4j:slf4j-jdk14:2.0.17")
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

tasks.register<JavaExec>("profileScheduling") {
    group = "verification"
    description = "Measure recommendation, SQLite reads and service calls with JFR"
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.tevnei.shiftplan.server.SchedulingProfileKt")
    jvmArgs("-Xms512m", "-Xmx512m", "-XX:+UseG1GC")
    args(rootProject.layout.projectDirectory.dir(".gradle/profiles").asFile,
        providers.gradleProperty("profileName").getOrElse("local"))
}
