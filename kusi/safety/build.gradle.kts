// Kusi additions that guard the loop on the phone and its logs. Android only; nothing in here
// computes or changes a dose. Wired in by one settings.gradle include and one :app dependency
// (see KUSI_PATCHES.md); the classes register themselves through Metro.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.metro)
    id("android-module-dependencies")
    id("test-module-dependencies")
}

android {
    namespace = "app.aaps.kusi.safety"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:interfaces"))
    implementation(project(":core:keys"))
    implementation(project(":core:objects"))
    implementation(project(":core:ui"))

    // WritableLogFileDefiner is a logback PropertyDefiner, named in app/src/main/assets/logback.xml
    implementation(libs.com.github.tony19.logback.android)

    testImplementation(project(":shared:tests"))
}
