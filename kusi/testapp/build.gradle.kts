// KUSI: "AAPS 4 Test" - the safety interlocks of the test build that runs next to the real AAPS on the same phone.
// This module is NOT in settings.gradle. Only kusi/testapp/kusi4test.init.gradle includes it, and only that init
// script adds it to :app, so the real build never contains it. Nothing in here computes or changes a dose.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.metro)
    id("android-module-dependencies")
    id("test-module-dependencies")
}

android {
    namespace = "app.aaps.kusi.testapp"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:interfaces"))
    implementation(project(":core:keys"))
    implementation(project(":core:objects"))
    implementation(project(":core:ui"))
    // ImportExportPrefsImpl: KusiTestImportExportPrefs wraps the stock import and export
    implementation(project(":implementation"))
    // ConfigBuilderImpl: KusiTestConfigBuilder runs the interlock before the stock plugin start
    implementation(project(":plugins:configuration"))

    implementation(libs.androidx.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":shared:tests"))
    // DataInbox: a constructor type of the stock ImportExportPrefsImpl that KusiTestNoCloudTest builds
    testImplementation(project(":core:utils"))
}
