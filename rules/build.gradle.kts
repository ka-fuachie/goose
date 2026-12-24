plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvm {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    macosArm64()

    sourceSets {
        commonMain { kotlin.srcDir("src/main/kotlin") }
        jvmMain { kotlin.srcDir("src/jvm/kotlin") }
        jvmTest {
            kotlin.srcDir("src/test/kotlin")
            dependencies { implementation(libs.junit) }
        }
    }
}
