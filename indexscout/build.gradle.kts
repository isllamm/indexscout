import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.maven.publish)
}

group = "io.github.isllamm"
version = "0.1.0-SNAPSHOT"

kotlin {
    explicitApi()

    // The public API is written down in the api folder. `checkKotlinAbi` fails when it changes by accident.
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()

    compilerOptions {
        // Room's test database needs an expect/actual object, which Kotlin still marks as beta.
        freeCompilerArgs.add("-Xexpect-actual-classes")
        allWarningsAsErrors = true
    }

    jvm {
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
    }
    iosArm64()
    iosSimulatorArm64()
    android {
        namespace = "io.github.isllamm.indexscout"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
        // "test" is what brings the common tests into the tests that run on a device.
        withDeviceTestBuilder { sourceSetTreeName = "test" }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    sourceSets {
        commonMain.dependencies {
            // Only the SQLite interfaces. The library itself does not depend on Room.
            api(libs.androidx.sqlite)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.androidx.room3.runtime)
            implementation(libs.androidx.sqlite.bundled)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.sqlite.framework)
            implementation(libs.androidx.test.runner)
        }
    }
}

// Room is used in tests only, so its code generator runs on the test source sets only.
dependencies {
    add("kspAndroidDeviceTest", libs.androidx.room3.compiler)
    add("kspJvmTest", libs.androidx.room3.compiler)
    add("kspIosArm64Test", libs.androidx.room3.compiler)
    add("kspIosSimulatorArm64Test", libs.androidx.room3.compiler)
}

mavenPublishing {
    publishToMavenCentral()
    signAllPublications()
    pom {
        name = "IndexScout"
        description = "Finds missing SQLite indexes in Kotlin Multiplatform apps that use Room."
        inceptionYear = "2026"
        url = "https://github.com/isllamm/indexscout"
        licenses {
            license {
                name = "Apache-2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
            }
        }
        developers {
            developer {
                id = "isllamm"
                name = "Islam Essam"
                email = "37776598+isllamm@users.noreply.github.com"
                url = "https://github.com/isllamm"
                organization = "isllamm"
                organizationUrl = "https://github.com/isllamm"
            }
        }
        scm {
            url = "https://github.com/isllamm/indexscout"
            connection = "scm:git:https://github.com/isllamm/indexscout.git"
            developerConnection = "scm:git:ssh://git@github.com/isllamm/indexscout.git"
        }
    }
}
