// KUSI: calm home. The optional simple start screen ("Calm home", setting kusi_calm_home, off by default), as its own
// module. Display and navigation only: every control ends in an existing AAPS dialog or path. Wired in by one
// settings.gradle include, one :app dependency and one hook in ComposeMainActivity's overview slot (KUSI_PATCHES.md).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.metro)
    alias(libs.plugins.compose.compiler)
    id("android-module-dependencies")
    id("test-module-dependencies")
    // Robolectric + compose-ui-test for the host and screenshot tests (JUnit4 runner, vintage engine)
    id("compose-test-module-dependencies")
}

android {
    namespace = "app.aaps.kusi.calmhome"
}

// KUSI: CalmHomeScreenshotTest writes one PNG per screen to -Pkusi.calmhome.renderDir=<dir> (nothing without it)
tasks.withType<Test>().configureEach {
    providers.gradleProperty("kusi.calmhome.renderDir").orNull?.let { systemProperty("kusi.calmhome.renderDir", it) }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:interfaces"))
    implementation(project(":core:keys"))
    implementation(project(":core:objects"))
    implementation(project(":core:ui"))
    // MainViewModel, GraphViewModel, ChipsViewModel, the stock notification sheet and banners
    implementation(project(":ui"))
    // WidgetLogic / LockWidgetLogic: the thresholds Calm home shares with the kusi widgets and the watch
    implementation(project(":kusi:widgets"))
    // KUSI: insulin flow. KusiConfirmWarning / KusiConfirmBuilder: the confirm chips use the watch's warnings and thresholds
    implementation(project(":kusi:confirmcore"))
    // KUSI: db-export. More → Database copy opens the Database copy plugin's screen (its class names the route)
    implementation(project(":kusi:dbexport"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":shared:tests"))
}
