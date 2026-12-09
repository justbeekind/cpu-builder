plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.serializationJson)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
