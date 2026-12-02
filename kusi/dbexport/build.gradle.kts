// KUSI: db-export. "Export database copy": a consistent single-file copy of the AAPS database (SQLite VACUUM INTO)
// in the AAPS folder, for What-If. Reads the database through its own read-only connection; computes nothing for the
// loop, changes no setting and sends nothing anywhere. Wired in by one settings.gradle include and one :app dependency
// (KUSI_PATCHES.md, track db-export); the plugin registers itself through Metro.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.metro)
    alias(libs.plugins.compose.compiler)
    id("android-module-dependencies")
    id("test-module-dependencies")
    // Robolectric + compose-ui-test for the screen's render and click tests (JUnit4 runner, vintage engine)
    id("compose-test-module-dependencies")
}

android {
    namespace = "app.aaps.kusi.dbexport"
}

// KUSI: DbExportScreenTest writes one PNG per state to -Pkusi.dbexport.renderDir=<dir>, DbExportJobTest its synthetic
// copy to -Pkusi.dbexport.sampleDir=<dir> (for a `whatif import` by hand); nothing without them
tasks.withType<Test>().configureEach {
    providers.gradleProperty("kusi.dbexport.renderDir").orNull?.let { systemProperty("kusi.dbexport.renderDir", it) }
    providers.gradleProperty("kusi.dbexport.sampleDir").orNull?.let { systemProperty("kusi.dbexport.sampleDir", it) }
}

// The engine opens the database with the same bundled SQLite that Room uses (one native library per process, so
// both share SQLite's file-lock bookkeeping). It is compiled against the Android artifact and gets it at run time
// from :database:impl. The unit tests run on the build machine, so they swap the Android artifact (natives for
// phones only) for the JVM one (natives for macOS and Linux), the engine the What-If tool runs as well.
val sqliteBundledVersion = libs.androidx.sqlite.bundled.get().version
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    exclude(group = "androidx.sqlite", module = "sqlite-bundled-android")
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:interfaces"))
    implementation(project(":core:keys"))
    implementation(project(":core:ui"))
    // DATABASE_VERSION (the schema the copy must have) and DatabaseConfig (which file the app opens)
    implementation(project(":database:impl"))
    compileOnly(libs.androidx.sqlite.bundled)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.kotlinx.coroutines.android)

    testImplementation("androidx.sqlite:sqlite-bundled-jvm:$sqliteBundledVersion")
    testImplementation(project(":shared:tests"))
}
