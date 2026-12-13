// Everything that does not need Android: talking to Drollery, and working out what was shared into the app.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    api("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.23.2")          // reading the pictures and videos of a shared web page
    compileOnly("org.json:json:20240303")          // Android has org.json built in
    testImplementation("org.json:json:20240303")
    testImplementation(kotlin("test"))
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}

tasks.test {
    useJUnitPlatform()
    // the live test runs only when these are set, and must not be skipped because of an earlier cached run
    inputs.property("live", System.getenv("DROLLERY_TEST_URL") ?: "")
}
