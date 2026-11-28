package app.aaps.ui.kusi

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: objectives-badge. The Objectives item of the main screen's bottom bar is never drawn in this build,
 * because the Objectives never restrict anything here (see [KusiObjectivesBadge]).
 *
 * OverviewScreen takes eleven view models, so it is read as source, like SmbTriangleHookTest does for
 * MainViewModel: a merge or port update that drops the hook, or lets the item reach the bar another way,
 * fails here.
 */
class KusiObjectivesBadgeTest {

    private val overviewScreen: String
        get() = File("src/commonMain/kotlin/app/aaps/ui/compose/main/OverviewScreen.kt").readText()

    /** The statement starting at "val [name] =", line comments removed, whitespace collapsed. */
    private fun statement(source: String, name: String): String {
        val start = source.indexOf("val $name =")
        check(start >= 0) { "val $name not found in OverviewScreen.kt" }
        val end = source.indexOf("\n    val ", start).takeIf { it >= 0 } ?: source.length
        return source.substring(start, end)
            .lines()
            .joinToString(" ") { it.substringBefore("//") }
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    @Test
    fun `the port's condition for the item gets the kusi rule as its last and-term`() {
        val condition = statement(overviewScreen, "showObjectivesSetup")

        // Only "&&" in the statement: the kusi term at the end then gates the whole condition.
        assertThat(condition).doesNotContain("||")
        assertThat(condition).matches(
            "val showObjectivesSetup = .+ && (app\\.aaps\\.ui\\.kusi\\.)?KusiObjectivesBadge\\.bottomBarItemAllowed\\(\\)"
        )
        // The port's own terms stay, so restricting Objectives would bring back the stock item unchanged.
        assertThat(condition).contains("config.APS && objectivesPlugin != null && objectivesTotal > 0")
        assertThat(condition).contains("objectivesDone < objectivesTotal && objectivesPlugin.isEnabled() && objectivesPlugin.hasComposeContent()")
    }

    @Test
    fun `everything the bar draws for the objectives follows that condition`() {
        val source = overviewScreen
        assertThat(statement(source, "objectivesSetupPlugin")).isEqualTo("val objectivesSetupPlugin = if (showObjectivesSetup) objectivesPlugin else null")
        assertThat(statement(source, "objectivesProgressText")).startsWith("val objectivesProgressText = if (showObjectivesSetup) ")
        assertThat(statement(source, "objectivesProgressDescription")).startsWith("val objectivesProgressDescription = if (showObjectivesSetup) ")
        // MainScreen hands these three to MainNavigationBar; nothing else of the objectives reaches it.
        assertThat(source).contains("objectivesSetupPlugin = objectivesSetupPlugin,")
        assertThat(source).contains("objectivesProgressText = objectivesProgressText,")
        assertThat(source).contains("objectivesProgressDescription = objectivesProgressDescription,")
    }

    @Test
    fun `the rule hides the item while the objectives never restrict, and only then`() {
        assertThat(KusiObjectivesBadge.OBJECTIVES_NEVER_RESTRICT).isTrue()
        assertThat(KusiObjectivesBadge.bottomBarItemAllowed()).isFalse()
        assertThat(KusiObjectivesBadge.bottomBarItemAllowed(objectivesNeverRestrict = true)).isFalse()
        assertThat(KusiObjectivesBadge.bottomBarItemAllowed(objectivesNeverRestrict = false)).isTrue()
    }

    @Test
    fun `the flag mirrors the objectives-off switch of the constraints module`() {
        // :ui cannot depend on :plugins:constraints, so the switch is read from its source. If the stock
        // restrictions come back (restrictionsOff = false), the item must come back with them: flip
        // KusiObjectivesBadge.OBJECTIVES_NEVER_RESTRICT too.
        val switch = File("../plugins/constraints/src/commonMain/kotlin/app/aaps/plugins/constraints/objectives/kusi/KusiObjectives.kt")
        check(switch.isFile) { "KusiObjectives.kt not found at ${switch.absolutePath}" }
        val initial = Regex("var restrictionsOff: Boolean = (true|false)").find(switch.readText())
        checkNotNull(initial) { "restrictionsOff initial value not found in KusiObjectives.kt" }
        assertThat(KusiObjectivesBadge.OBJECTIVES_NEVER_RESTRICT).isEqualTo(initial.groupValues[1].toBoolean())
    }
}
