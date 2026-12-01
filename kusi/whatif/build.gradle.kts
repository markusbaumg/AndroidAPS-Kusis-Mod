// KUSI: What-If AutoISF. A desktop command line tool that runs the phone's own AutoISF pre-step and
// determine_basal (the jvm variant of the multiplatform dosing modules) on loops the phone recorded.
//
// A plain `kotlin("jvm")` module, like :desktop:shell: Gradle resolves the `jvm` variant of every
// multiplatform module it depends on, so no Android class is on its classpath. Nothing may depend on
// this module (guard at the end of this file), so it never reaches :app or :wear.
//
// Install:  ./gradlew :kusi:whatif:installDist     Run: kusi/whatif/build/install/whatif/bin/whatif help
import java.net.URI
import java.security.MessageDigest

plugins {
    kotlin("jvm")
    id("kotlinx-serialization")
    application
}

java {
    sourceCompatibility = Versions.javaVersion
    targetCompatibility = Versions.javaVersion
}

dependencies {
    implementation(project(":plugins:aps"))        // DetermineBasalAutoISF, OpenAPSAutoISFPlugin
    implementation(project(":core:interfaces"))    // GlucoseStatusAutoIsf, IobTotal, OapsProfileAutoIsf, RT, ...
    implementation(project(":core:keys"))          // BooleanKey/DoubleKey/IntKey: names, defaults, min/max
    implementation(project(":core:data"))
    implementation(project(":core:objects"))       // ConstraintObject (oracle), TT.target()
    implementation(platform(libs.kotlinx.serialization.bom))
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.kotlinx.coroutines.bom))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.sqlite.bundled)   // the phone's SQLite engine, natives for macOS and Linux
    // variant files (YAML); a direct coordinate, so the shared version catalog stays untouched. The same
    // version reaches :app already (ktor-openapi-schema), so this adds no new artifact to the build.
    implementation("com.charleskorn.kaml:kaml:0.79.0")
    // Runtime, not test only: stubs the final GlucoseStatusCalculatorAutoIsf (a maintainer decision: the one mock).
    implementation(libs.org.mockito.kotlin)

    testImplementation(kotlin("test"))
    testRuntimeOnly(libs.org.junit.platform.launcher)
}

application {
    mainClass.set("app.aaps.kusi.whatif.MainKt")
    applicationName = "whatif"
    // The phone's zone and number format (Main sets them again before any AAPS class loads); Mockito
    // attaches its agent at run time; the bundled SQLite loads a native library; the tool keeps a few
    // hundred MB of loop inputs in memory.
    applicationDefaultJvmArgs = listOf(
        "-Duser.timezone=Europe/Zurich", "-Duser.language=en", "-Duser.country=US",
        "-XX:+EnableDynamicAgentLoading", "-Xshare:off", "--enable-native-access=ALL-UNNAMED", "-Xmx4g"
    )
}

// installDist copies the runtime classpath into one lib/ folder, by file name. The Compose runtime that
// :plugins:aps brings pulls in both androidx.lifecycle and org.jetbrains.androidx.lifecycle, and the
// JetBrains ones are empty redirects (licence file only) with the same jar names. They are left out of
// the folder; any other clash still fails the build.
distributions.named("main") {
    contents {
        duplicatesStrategy = DuplicatesStrategy.FAIL
        eachFile { if (file.path.contains("/org.jetbrains.androidx.lifecycle/")) exclude() }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    systemProperty("user.timezone", "Europe/Zurich")
    systemProperty("user.language", "en")
    systemProperty("user.country", "US")
    jvmArgs("-XX:+EnableDynamicAgentLoading", "-Xshare:off", "--enable-native-access=ALL-UNNAMED")
    maxHeapSize = "1536m"   // CI budgets 3 test JVMs of 1536m (kusi-ci.yml, "Size the JVMs for a hosted runner")
}

// ---------------------------------------------------------------------------------------------------
// Version pinning (DESIGN 4.7): the engine commit, whether the dosing paths are dirty, and a sha256 over
// the dosing files, compiled into BuildInfo so every output names the code it ran.
// ---------------------------------------------------------------------------------------------------
val dosingPaths: List<String> = file("dosing-paths.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

fun gitOrUnknown(vararg args: String): Provider<String> =
    providers.exec {
        commandLine("git", *args)
        workingDir = rootDir
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim() }.orElse("unknown")

abstract class GenerateBuildInfo : DefaultTask() {

    @get:Input abstract val commit: Property<String>
    @get:Input abstract val dirtyPaths: Property<String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val dosingFiles: ConfigurableFileCollection
    @get:Input abstract val rootPath: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val root = File(rootPath.get())
        val digest = MessageDigest.getInstance("SHA-256")
        val files = dosingFiles.asFileTree.files.filter { it.isFile }.sortedBy { it.relativeTo(root).invariantSeparatorsPath }
        for (f in files) {
            digest.update(f.relativeTo(root).invariantSeparatorsPath.toByteArray())
            digest.update(0)
            digest.update(f.readBytes())
        }
        val fingerprint = if (files.isEmpty()) "unknown" else digest.digest().joinToString("") { "%02x".format(it) }.take(16)
        val dirty = dirtyPaths.get().isNotBlank() && dirtyPaths.get() != "unknown"
        val out = outputDir.get().asFile.resolve("app/aaps/kusi/whatif/BuildInfo.kt")
        out.parentFile.mkdirs()
        out.writeText(
            """
            |// Generated by :kusi:whatif:generateBuildInfo. Do not edit.
            |package app.aaps.kusi.whatif
            |
            |object BuildInfo {
            |    /** Commit the engine was built from (git rev-parse --short=10 HEAD). */
            |    const val ENGINE_COMMIT = "${commit.get().ifBlank { "unknown" }}"
            |    /** True when the dosing paths had uncommitted changes at build time. */
            |    const val DOSING_DIRTY = $dirty
            |    /** sha256 (first 16 hex) over the files under dosing-paths.txt. */
            |    const val DOSING_FINGERPRINT = "$fingerprint"
            |    /** Number of dosing files in the fingerprint. */
            |    const val DOSING_FILES = ${files.size}
            |}
            |""".trimMargin()
        )
    }
}

val generateBuildInfo = tasks.register<GenerateBuildInfo>("generateBuildInfo") {
    commit.set(gitOrUnknown("rev-parse", "--short=10", "HEAD"))
    dirtyPaths.set(gitOrUnknown("status", "--porcelain", "--", *dosingPaths.toTypedArray()))
    dosingFiles.from(dosingPaths.map { rootProject.file(it) })
    rootPath.set(rootDir.absolutePath)
    outputDir.set(layout.buildDirectory.dir("generated/buildinfo/kotlin"))
}
kotlin.sourceSets.named("main") { kotlin.srcDir(generateBuildInfo.map { it.outputDir }) }

// checkDosingEquivalence: every phone build listed in dosing-equivalent-builds.txt must have the same
// dosing code as HEAD. Commits that are not in the local clone (shallow CI) are skipped and named.
// A .kt file whose only differences are whole comment lines (// lines and /* ... */ blocks, e.g. KDoc
// wording) counts as the same code and is named in the output; any other changed line fails.
/** The lines of a Kotlin file without whole comment lines: `//` lines and lines inside `/* ... */` blocks. */
fun codeLines(text: String): List<String> {
    val out = ArrayList<String>()
    var inBlock = false
    for (raw in text.lines()) {
        var line = raw.trim()
        if (inBlock) {
            val end = line.indexOf("*/")
            if (end < 0) continue
            inBlock = false
            line = line.substring(end + 2).trim()
        } else if (line.startsWith("/*")) {
            val end = line.indexOf("*/", 2)
            if (end < 0) {
                inBlock = true
                continue
            }
            line = line.substring(end + 2).trim()
        }
        if (line.isEmpty() || line.startsWith("//")) continue
        out += line
    }
    return out
}

tasks.register("checkDosingEquivalence") {
    group = "verification"
    description = "Fails when a build listed in dosing-equivalent-builds.txt differs from HEAD in the dosing paths."
    val listFile = file("src/main/resources/whatif/dosing-equivalent-builds.txt")
    val paths = dosingPaths
    val root = rootDir
    inputs.file(listFile)
    doLast {
        // runs git and returns (exit code, output); the output is read so a full pipe never blocks git
        fun git(vararg a: String): Pair<Int, String> {
            val p = ProcessBuilder(listOf("git") + a).directory(root).redirectErrorStream(true).start()
            val text = p.inputStream.bufferedReader().readText()
            return p.waitFor() to text.trim()
        }
        val commits = listFile.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\s+"))[0] }
        val failed = mutableListOf<String>()
        for (c in commits) {
            if (git("cat-file", "-e", "$c^{commit}").first != 0) {
                logger.lifecycle("checkDosingEquivalence: $c not in this clone, skipped")
                continue
            }
            val (exit, out) = git("diff", "--name-only", c, "HEAD", "--", *paths.toTypedArray())
            if (exit != 0) throw GradleException("git diff failed for $c: $out")
            val changed = out.lines().filter { it.isNotBlank() }
            val commentOnly = changed.filter { f ->
                f.endsWith(".kt") && git("cat-file", "-e", "$c:$f").first == 0 && git("cat-file", "-e", "HEAD:$f").first == 0 &&
                    codeLines(git("show", "$c:$f").second) == codeLines(git("show", "HEAD:$f").second)
            }
            val codeChanged = changed - commentOnly.toSet()
            val note = if (commentOnly.isEmpty()) "" else " (comment lines differ in ${commentOnly.joinToString()})"
            logger.lifecycle("checkDosingEquivalence: $c ${if (codeChanged.isEmpty()) "same dosing code as HEAD$note" else "DIFFERS from HEAD: ${codeChanged.take(5).joinToString()}"}")
            if (codeChanged.isNotEmpty()) failed += c
        }
        if (failed.isNotEmpty()) throw GradleException("Dosing code differs from HEAD for ${failed.joinToString()}: remove them from dosing-equivalent-builds.txt or rebuild the tool from the phone's commit.")
    }
}

// privacyCheck (DESIGN 7.4): no export, database, tar or personal string may be tracked under kusi/whatif.
// The check holds no personal string itself. It fails on
// - a SQLite, tar, gzip or zip file, a file over 1 MB;
// - a YAML file outside src/ (private variant files with phone values belong in the home folder);
// - a home-folder path (macOS and Linux), this machine's home folder or user name (built in, no personal data);
// - any string of the deny list: WHATIF_DENY (comma separated), the untracked ~/.config/whatif-autoisf/deny.txt,
//   and the host of WHATIF_NS_URL when that is set.
// The shared files this module adds a line to (README.md, docs/kusi/KUSI_CHANGES.md, the CI workflow) get the file and path
// checks too; the deny list is for the module only, as those files name the public repository and its owner.
tasks.register("privacyCheck") {
    group = "verification"
    description = "Fails when a tracked file under kusi/whatif looks like health data or holds a denied string."
    val root = rootDir
    val home = System.getProperty("user.home")
    val user = System.getProperty("user.name") ?: ""
    val denyEnv = providers.environmentVariable("WHATIF_DENY").orElse("")
    val nsUrl = providers.environmentVariable("WHATIF_NS_URL").orElse("")
    doLast {
        fun tracked(vararg paths: String): List<String> {
            val proc = ProcessBuilder(listOf("git", "ls-files", "-z", "--") + paths).directory(root).redirectError(ProcessBuilder.Redirect.INHERIT).start()
            val out = proc.inputStream.readBytes().toString(Charsets.UTF_8).split('\u0000').filter { it.isNotEmpty() }
            if (proc.waitFor() != 0) throw GradleException("privacyCheck: git ls-files failed, nothing was checked")
            return out
        }
        val module = tracked("kusi/whatif")
        if (module.isEmpty()) throw GradleException("privacyCheck: no tracked file under kusi/whatif, nothing was checked")
        val shared = tracked("README.md", "docs/kusi/KUSI_CHANGES.md", ".github/workflows/kusi-ci.yml")
        val deny = (denyEnv.get().split(',') + File(home, ".config/whatif-autoisf/deny.txt").let { if (it.isFile) it.readLines(Charsets.UTF_8) else emptyList() })
            .map { it.trim() }.filter { it.length >= 3 && !it.startsWith("#") }.toMutableList()
        nsUrl.get().takeIf { it.isNotBlank() }?.let { url -> runCatching { URI(url).host }.getOrNull()?.let { deny += it } }
        // built in: the folder names are joined here so this file does not match itself
        val paths = listOf("Users", "home").map { "/$it/" } + listOfNotNull(home?.takeIf { it.length >= 4 && it != "/root" })
        // the user name as a whole word; generic CI and system accounts are skipped (they are common words)
        val userWord = user.takeIf { it.length >= 4 && it.lowercase() !in setOf("runner", "root", "user", "admin", "build", "builder", "jenkins", "gradle", "ubuntu", "github", "docker") }
            ?.let { Regex("(?<![A-Za-z0-9_])" + Regex.escape(it) + "(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE) }
        val problems = mutableListOf<String>()
        for (path in module + shared) {
            val f = File(root, path)
            if (!f.isFile) continue
            val bytes = f.readBytes()
            if (bytes.size > 1_000_000) problems += "$path: larger than 1 MB"
            if (bytes.size >= 15 && String(bytes, 0, 15, Charsets.ISO_8859_1) == "SQLite format 3") problems += "$path: SQLite database"
            if (bytes.size >= 262 && String(bytes, 257, 5, Charsets.ISO_8859_1) == "ustar") problems += "$path: tar archive"
            if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) problems += "$path: gzip archive"
            if (bytes.size >= 4 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "PK\u0003\u0004") problems += "$path: zip archive"
            if (path in module && (path.endsWith(".yaml") || path.endsWith(".yml")) && !path.startsWith("kusi/whatif/src/")) problems += "$path: YAML outside src/ (keep variant files in the home folder)"
            val text = String(bytes, Charsets.UTF_8)
            paths.forEachIndexed { i, p -> if (text.contains(p)) problems += "$path: contains a home-folder path (pattern ${i + 1})" }
            if (userWord != null && userWord.containsMatchIn(text)) problems += "$path: contains this machine's user name"
            if (path in module) deny.forEachIndexed { i, d -> if (text.contains(d, ignoreCase = true)) problems += "$path: contains denied string number ${i + 1}" }
        }
        if (problems.isNotEmpty()) throw GradleException("privacyCheck failed:\n" + problems.joinToString("\n"))
        logger.lifecycle("privacyCheck: ${module.size} tracked files under kusi/whatif and ${shared.size} shared files, ${deny.size} denied strings, OK")
    }
}

// Guard: no other module may depend on this one, so it can never reach the phone or watch app. Checked
// when the build is configured, so every build (including the app builds and CI) enforces it.
gradle.projectsEvaluated {
    val self = project.path
    rootProject.allprojects.filter { it.path != self }.forEach { other ->
        other.configurations.forEach { conf ->
            conf.dependencies.withType<ProjectDependency>().forEach { dep ->
                if (dep.path == self) throw GradleException("${other.path} ($conf) depends on $self. What-If AutoISF must stay out of the apps.")
            }
        }
    }
}
