import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":game"))
    implementation(project(":core"))

    implementation(compose.desktop.currentOs)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.uiToolingPreview)
    implementation(libs.kotlinx.coroutinesSwing)

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

compose.desktop {
    application {
        mainClass = "edu.uconn.cpubuilder.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "cpu-builder"
            packageVersion = "1.0.0"
            appResourcesRootDir.set(project.layout.projectDirectory.dir("packaging"))

            windows {
                // Must never change: it lets a newer .msi replace an older install instead of sitting beside it.
                upgradeUuid = "af719e95-9cb2-41f1-a1ab-5ed0a72793bb"
            }
        }
    }
}

// Under WSLg, Mesa's default driver cannot give Skia an OpenGL context, so the app falls back to slow CPU rendering.
// The Direct3D-backed driver works; pick it for `run` unless the caller already chose one.
tasks.withType<JavaExec>().configureEach {
    if (System.getenv("WSL_DISTRO_NAME") != null && System.getenv("GALLIUM_DRIVER") == null) {
        environment("GALLIUM_DRIVER", "d3d12")
    }
}
