plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

val frameworks = org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFrameworkConfig(project, "Shared")

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    macosArm64 {
        binaries.framework {
            baseName = "Shared"
            isStatic = true
            export(project(":rules"))
            frameworks.add(this)
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir("src/main/kotlin")
            dependencies { api(project(":rules")) }
        }
        jvmMain { kotlin.srcDir("src/jvm/kotlin") }
        jvmTest {
            kotlin.srcDir("src/test/kotlin")
            dependencies { implementation(libs.junit) }
        }
    }
}
