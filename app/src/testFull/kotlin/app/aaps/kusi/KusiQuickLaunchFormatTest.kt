package app.aaps.kusi

import app.aaps.core.interfaces.automation.Automation
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.ProfileRepository
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.resources.TextResolver
import app.aaps.core.interfaces.scenes.SceneStore
import app.aaps.core.interfaces.source.DexcomBoyda
import app.aaps.core.interfaces.source.XDripSource
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.interfaces.NonPreferenceKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.objects.wizard.QuickWizard
import app.aaps.di.metro.AppRootGraph
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.maintenance.migration.kusi.KusiQuickLaunchMigration
import app.aaps.shared.tests.aapsClassesOnClasspath
import app.aaps.ui.compose.navigation.ElementAvailability
import app.aaps.ui.compose.quickLaunch.QuickLaunchAction
import app.aaps.ui.compose.quickLaunch.QuickLaunchResolver
import app.aaps.ui.compose.quickLaunch.QuickLaunchSerializer
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

/**
 * KUSI: quick-launch. `KusiQuickLaunchMigration` (`:implementation`) writes the toolbar of the port without reaching
 * its reader, `QuickLaunchSerializer` (`:ui`). Only `:app` sees both, so only here can it be checked that the port reads
 * back exactly the actions the migration means, and that a port update that changes the format or a type fails here.
 */
class KusiQuickLaunchFormatTest {

    /** The owner's six switches of 3.4 (shared_prefs of the phone copy, 27 Nov 2026). */
    private val ownerFlags: Map<String, Any?> = mapOf(
        "show_treatment_button" to false,
        "show_insulin_button" to true,
        "show_carbs_button" to true,
        "show_wizard_button" to true,
        "show_calibration_button" to false,
        "show_cgm_button" to false
    )

    private val ownerActions = listOf(QuickLaunchAction.Insulin, QuickLaunchAction.Carbs, QuickLaunchAction.Wizard, QuickLaunchAction.QuickLaunchConfig)

    /** The resolver the toolbar validates with on every load (`MainViewModel.refreshQuickLaunch`): what it rejects it removes for good. */
    private fun resolver(): QuickLaunchResolver = QuickLaunchResolver(
        mock<Preferences>(), mock<QuickWizard>(), mock<Automation>(), mock<ActivePlugin>(), mock<ProfileRepository>(),
        mock<ProfileUtil>(), mock<SceneStore>(), mock<TextResolver>(),
        ElementAvailability(mock<XDripSource>(), mock<DexcomBoyda>(), mock<ActivePlugin>())
    )

    @Test fun `the owner's switches, run through the migration, are read by the port as Insulin, Carbs, Bolus wizard and the gear`() {
        val store = FileKeyValueStore(ownerFlags)
        KusiQuickLaunchMigration.migrate(store, mock())
        val written = store.getAll()[KusiQuickLaunchMigration.NEW_KEY] as String
        assertThat(QuickLaunchSerializer.fromJson(written)).containsExactlyElementsIn(ownerActions).inOrder()
    }

    @Test fun `the migration writes the very text the port's serializer writes for those actions`() {
        val store = FileKeyValueStore(ownerFlags)
        KusiQuickLaunchMigration.migrate(store, mock())
        assertThat(store.getAll()[KusiQuickLaunchMigration.NEW_KEY]).isEqualTo(QuickLaunchSerializer.toJson(ownerActions))
    }

    @Test fun `the toolbar keeps them - the validation on load removes none of them`() {
        val resolver = resolver()
        for (action in ownerActions) assertThat(resolver.isValid(action)).isTrue()
    }

    @Test fun `every 3_4 button maps to the port's action of the same dialog, and the gear is the port's gear`() {
        val expected = mapOf(
            "show_treatment_button" to QuickLaunchAction.Treatment,
            "show_insulin_button" to QuickLaunchAction.Insulin,
            "show_carbs_button" to QuickLaunchAction.Carbs,
            "show_wizard_button" to QuickLaunchAction.Wizard,
            "show_calibration_button" to QuickLaunchAction.Calibration,
            "show_cgm_button" to QuickLaunchAction.Cgm
        )
        assertThat(KusiQuickLaunchMigration.OLD_BUTTONS.map { it.key }).containsExactlyElementsIn(expected.keys).inOrder()
        for (button in KusiQuickLaunchMigration.OLD_BUTTONS) {
            assertThat(button.typeId).isEqualTo(expected.getValue(button.key).typeId)
            assertThat(QuickLaunchAction.fromTypeId(button.typeId)).isEqualTo(expected.getValue(button.key))
        }
        assertThat(KusiQuickLaunchMigration.GEAR).isEqualTo(QuickLaunchAction.QuickLaunchConfig.typeId)
    }

    @Test fun `any set of switches is read back as exactly the converted actions`() {
        val buttons = KusiQuickLaunchMigration.OLD_BUTTONS
        // every subset of the six switches
        for (mask in 1 until (1 shl buttons.size)) {
            val flags = buttons.mapIndexed { i, b -> b.key to (mask and (1 shl i) != 0) }.toMap()
            val types = KusiQuickLaunchMigration.convert(flags)!!
            val actions = types.map { QuickLaunchAction.fromTypeId(it)!! }
            assertThat(QuickLaunchSerializer.fromJson(KusiQuickLaunchMigration.toJson(types))).containsExactlyElementsIn(actions).inOrder()
            assertThat(KusiQuickLaunchMigration.toJson(types)).isEqualTo(QuickLaunchSerializer.toJson(actions))
        }
    }

    @Test fun `the premise - the port's stock default reads as the gear alone`() {
        // "wizard" is no action type of the port (the wizard's is "bolus_wizard"). If a port update fixes the default,
        // this fails: then check whether the migration is still wanted.
        assertThat(QuickLaunchSerializer.fromJson(StringNonKey.QuickLaunchActions.defaultValue)).containsExactly(QuickLaunchAction.QuickLaunchConfig)
    }

    @Test fun `the done flag and the toolbar are keys of this build, the 3_4 switches still are`() {
        val keys = aapsClassesOnClasspath(listOf(AppRootGraph::class.java))
            .filter { NonPreferenceKey::class.java.isAssignableFrom(it) && it.isEnum }
            .flatMap { it.enumConstants.orEmpty().toList() }
            .filterIsInstance<NonPreferenceKey>()
            .map { it.key }
        assertThat(keys).contains(KusiQuickLaunchMigration.NEW_KEY)
        assertThat(keys).contains(KusiQuickLaunchMigration.DONE_KEY)
        assertThat(keys).containsAtLeastElementsIn(KusiQuickLaunchMigration.OLD_BUTTONS.map { it.key })
    }
}
