// KUSI: replay harness. Test-only module: it has no production sources and no other module depends on it.
// It compares the dosing inputs and outputs of this port with AutoISF 3.2.1 (reference copies in the
// test package kusi.reference321). Run with: :kusi:replay:testAndroidHostTest
plugins {
    id("kmp-android-library")
}

kotlin {
    android {
        namespace = "kusi.replay"
        withHostTest {
            // The shared test base reads string ids of :core:ui; their R classes are only on the test
            // classpath with this, as in :workflow.
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    sourceSets {
        getByName("androidHostTest") {
            dependencies {
                implementation(project(":core:data"))
                implementation(project(":core:interfaces"))
                implementation(project(":core:keys"))
                implementation(project(":core:objects"))
                implementation(project(":core:utils"))
                implementation(project(":core:ui"))
                implementation(project(":implementation"))
                implementation(project(":plugins:aps"))
                implementation(project(":plugins:main"))
                implementation(project(":workflow"))
                implementation(project(":shared:impl"))
                implementation(project(":shared:tests"))

                implementation(kotlin("test"))
                implementation(libs.androidx.collection)
                implementation(libs.org.junit.jupiter)
                implementation(libs.org.junit.jupiter.api)
                implementation(libs.org.mockito.junit.jupiter)
                implementation(libs.org.mockito.kotlin)
                implementation(libs.com.google.truth)
                implementation(libs.kotlinx.coroutines.test)
                // The real org.json: isReturnDefaultValues makes the platform stub answer null rather
                // than throwing, which NPEs the shared profile fixtures in TestBaseWithProfile.
                implementation(libs.org.json.android)
                runtimeOnly(libs.org.junit.platform.launcher)
            }
        }
    }
}
