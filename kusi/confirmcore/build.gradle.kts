import kotlin.math.min

// KUSI: insulin flow. The confirm warnings the watch shows (KusiConfirmWarning, KusiConfirmBuilder), shared with the
// phone's Calm home insulin flow so both use the same warnings and thresholds. Pure Kotlin, display only: nothing here
// is sent, delivered or blocks a confirm. Moved unchanged from :wear. Phone and watch must be installed as a matched pair.
// Tests: :kusi:confirmcore:jvmTest
plugins {
    id("kmp-android-library")
}

kotlin {
    android {
        namespace = "app.aaps.kusi.confirmcore"
        minSdk = min(Versions.minSdk, Versions.wearMinSdk)  // used by the wear module
        withHostTest { }
    }

    sourceSets {
        commonMain {
            dependencies {
                // KusiConfirmInputs, the plain values the phone sends to the watch
                api(project(":core:interfaces"))
            }
        }
        getByName("jvmTest") {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.org.junit.jupiter)
                implementation(libs.org.junit.jupiter.api)
                runtimeOnly(libs.org.junit.platform.launcher)
                implementation(libs.com.google.truth)
            }
        }
    }
}
