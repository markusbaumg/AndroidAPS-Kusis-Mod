// KUSI: phone widgets. The kusi home-screen and lock-screen widgets, the quick-bolus confirmation and the wizard
// entry, as their own module next to the stock widgets in :ui.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.metro)
    alias(libs.plugins.compose.compiler)
    id("android-module-dependencies")
    id("test-module-dependencies")
}

android {
    namespace = "app.aaps.kusi.widgets"
    // KUSI: quick bolus of the home widget. Off unless the build passes -Pkusi.widget.quickBolus=true (the test app does)
    buildFeatures { buildConfig = true }
    defaultConfig {
        buildConfigField("boolean", "KUSI_QUICK_BOLUS", (providers.gradleProperty("kusi.widget.quickBolus").orNull == "true").toString())
    }
}

// KUSI: KusiWidgetLayoutTest writes a PNG per audited case to -Pkusi.widget.renderDir=<dir> (nothing without it)
tasks.withType<Test>().configureEach {
    providers.gradleProperty("kusi.widget.renderDir").orNull?.let { systemProperty("kusi.widget.renderDir", it) }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:interfaces"))
    implementation(project(":core:keys"))
    implementation(project(":core:objects"))
    implementation(project(":core:ui"))
    // KUSI HW11: KusiAgeBands, the one glucose-age / loop-age table shared with Calm home and the watch faces
    implementation(project(":kusi:confirmcore"))
    // WidgetUpdaterImpl: KusiWidgetUpdater wraps the stock updater
    implementation(project(":ui"))
    // BiometricCheck for the protection prompt of the bolus confirmation
    implementation(project(":implementation"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.collection)
    implementation(libs.com.google.android.material)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":shared:tests"))
    // KusiWidgetLayoutTest lays the RemoteViews out with the real framework code (JUnit4 runner, hence the vintage engine)
    testImplementation(libs.org.robolectric)
    testRuntimeOnly(libs.org.junit.vintage.engine)
}
