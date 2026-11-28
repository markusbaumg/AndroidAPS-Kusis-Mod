package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.StringNonKey
import app.aaps.core.keys.interfaces.AppPlatform
import app.aaps.core.keys.kusi.KusiQuickLaunchBooleanNonKey
import app.aaps.implementation.maintenance.migration.FileKeyValueStore
import app.aaps.implementation.maintenance.migration.PreferenceMigrations
import app.aaps.implementation.sharedPreferences.PreferencesImpl
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

/**
 * KUSI: quick-launch. The one-tap buttons of the 3.4 overview (`show_*_button`) are put on the quick-launch toolbar of
 * the port (`quick_launch_actions`) once. See [KusiQuickLaunchMigration]. That the port's reader takes the written text
 * as exactly these actions is checked in `:app` (`KusiQuickLaunchFormatTest`), where the reader is visible.
 */
class KusiQuickLaunchMigrationTest {

    private val new = KusiQuickLaunchMigration.NEW_KEY
    private val done = KusiQuickLaunchMigration.DONE_KEY
    private val logger = mock<AAPSLogger>()

    /**
     * The six switches as they are in the owner's 3.4 store: all six stored as booleans in
     * `shared_prefs/info.nightscout.androidaps_preferences.xml` of the copy of his phone data on emulator-5580 (read
     * there on 28 Nov 2026; the file the port moves into its own store on the first start), no `quick_launch_actions`.
     */
    private val ownerFlags: Map<String, Any?> = mapOf(
        "show_treatment_button" to false,
        "show_insulin_button" to true,
        "show_carbs_button" to true,
        "show_wizard_button" to true,
        "show_calibration_button" to false,
        "show_cgm_button" to false
    )

    /** What the owner's toolbar is stored as after the migration: Insulin, Carbs, Bolus wizard, gear (3.4 order). */
    private val ownerToolbar = """[{"type":"insulin"},{"type":"carbs"},{"type":"bolus_wizard"},{"type":"quick_launch_config"}]"""

    private val allOff: Map<String, Any?> = ownerFlags.mapValues { false }

    private fun migrated(values: Map<String, Any?>): FileKeyValueStore =
        FileKeyValueStore(values).also { KusiQuickLaunchMigration.migrate(it, logger) }

    private fun preferences(store: FileKeyValueStore): PreferencesImpl {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        whenever(config.AAPSCLIENT).thenReturn(false)
        whenever(config.platform).thenReturn(AppPlatform.Android)
        return PreferencesImpl(store, { mock() }, { mock() }, { mock() }, mock(), config, mock())
    }

    private fun preferenceMigrations(): PreferenceMigrations {
        val config = mock<Config>()
        whenever(config.APS).thenReturn(true)
        val dateUtil = mock<DateUtil>()
        whenever(dateUtil.now()).thenReturn(1_700_000_000_000L)
        return PreferenceMigrations(logger, config, mock<PersistenceLayer>(), dateUtil, mock<ProfileUtil>())
    }

    // ----- names and table -----

    @Test fun `the names are the port's toolbar key and the kusi done flag`() {
        assertThat(new).isEqualTo("quick_launch_actions")
        assertThat(new).isEqualTo(StringNonKey.QuickLaunchActions.key)
        assertThat(done).isEqualTo("kusi_quick_launch_migrated")
        assertThat(KusiQuickLaunchBooleanNonKey.Migrated.defaultValue).isFalse()
        assertThat(KusiQuickLaunchBooleanNonKey.Migrated.exportable).isTrue()
        assertThat(KusiQuickLaunchBooleanNonKey.Migrated.sync).isNull()
    }

    @Test fun `the 3_4 switches are the six overview buttons, in the order of the 3_4 overview, under the names the port still has`() {
        // overview_buttons_layout.xml of feature/kusi/3.4.2.6: treatment, insulin, carbs, wizard, calibration, cgm
        assertThat(KusiQuickLaunchMigration.OLD_BUTTONS.map { it.key }).containsExactly(
            BooleanKey.OverviewShowTreatmentButton.key,
            BooleanKey.OverviewShowInsulinButton.key,
            BooleanKey.OverviewShowCarbsButton.key,
            BooleanKey.OverviewShowWizardButton.key,
            BooleanKey.OverviewShowCalibrationButton.key,
            BooleanKey.OverviewShowCgmButton.key
        ).inOrder()
        assertThat(KusiQuickLaunchMigration.OLD_BUTTONS.map { it.typeId })
            .containsExactly("treatment", "insulin", "carbs", "bolus_wizard", "calibration", "cgm_xdrip").inOrder()
        // the four 3.4 showed on every build (CGM and calibration: showInNsClientMode = false)
        assertThat(KusiQuickLaunchMigration.SIGNATURE)
            .containsExactly("show_treatment_button", "show_insulin_button", "show_carbs_button", "show_wizard_button")
    }

    @Test fun `the port's stock default is not touched`() {
        // the text whose "wizard" resolves to nothing, so stock 4.x shows only the gear; this build leaves it as it is
        assertThat(StringNonKey.QuickLaunchActions.defaultValue).isEqualTo("""[{"type":"wizard"},{"type":"quick_launch_config"}]""")
    }

    // ----- the owner -----

    @Test fun `the owner's 3_4 switches become Insulin, Carbs, Bolus wizard and the gear`() {
        val store = migrated(ownerFlags + ("simple_mode" to false))
        assertThat(store.getAll()[new]).isEqualTo(ownerToolbar)
        assertThat(store.getAll()[done]).isEqualTo(true)
    }

    @Test fun `the switches stay as they are - in the port they choose the buttons of the Treatments sheet`() {
        val store = migrated(ownerFlags)
        for ((name, value) in ownerFlags) assertThat(store.getAll()[name]).isEqualTo(value)
    }

    @Test fun `the owner's switches from a 3_4 export file, where every value is text, give the same toolbar`() {
        val store = migrated(ownerFlags.mapValues { it.value.toString() })
        assertThat(store.asTextMap()[new]).isEqualTo(ownerToolbar)
        assertThat(store.asTextMap()[done]).isEqualTo("true")
    }

    @Test fun `one log line, naming the key and the toolbar written`() {
        migrated(ownerFlags)
        val line = argumentCaptor<String>()
        verify(logger, times(1)).info(eq(LTag.CORE), line.capture())
        assertThat(line.firstValue).isEqualTo("KUSI: quick-launch: 3.4 overview buttons carried over to 'quick_launch_actions' = $ownerToolbar")
        verify(logger, never()).warn(any<LTag>(), any<String>())
        verify(logger, never()).error(any<LTag>(), any<String>(), any<Throwable>())
    }

    // ----- each switch, and the 3.4 order -----

    @Test fun `each switch alone gives its button and the gear`() {
        for (button in KusiQuickLaunchMigration.OLD_BUTTONS) {
            val store = migrated(allOff + (button.key to true))
            assertThat(store.getAll()[new]).isEqualTo("""[{"type":"${button.typeId}"},{"type":"quick_launch_config"}]""")
        }
    }

    @Test fun `all six on keep the 3_4 order`() {
        val store = migrated(ownerFlags.mapValues { true })
        assertThat(store.getAll()[new]).isEqualTo(
            """[{"type":"treatment"},{"type":"insulin"},{"type":"carbs"},{"type":"bolus_wizard"},{"type":"calibration"},{"type":"cgm_xdrip"},{"type":"quick_launch_config"}]"""
        )
    }

    // ----- nothing to carry over: the stock toolbar stays -----

    @Test fun `all switches off - nothing written, the port's stock default applies`() {
        val store = migrated(allOff)
        assertThat(store.contains(new)).isFalse()
        assertThat(store.getAll()[done]).isEqualTo(true)
        assertThat(preferences(store).get(StringNonKey.QuickLaunchActions)).isEqualTo(StringNonKey.QuickLaunchActions.defaultValue)
    }

    @Test fun `a fresh install - no switch stored - nothing written, not even the done flag`() {
        assertThat(migrated(emptyMap()).getAll()).isEmpty()
        assertThat(migrated(mapOf("simple_mode" to true, "units" to "mg/dl")).getAll())
            .containsExactly("simple_mode", true, "units", "mg/dl")
        verify(logger, never()).info(any<LTag>(), any<String>())
        verify(logger, never()).debug(any<LTag>(), any<String>())
    }

    @Test fun `a fresh install keeps the stock toolbar while one of the four Treatments-sheet switches has never been changed`() {
        // 4.x stores a switch only when it is changed, one by one; show_treatment_button is never changed here
        val store = migrated(emptyMap())
        store.putBoolean("show_insulin_button", true)
        KusiQuickLaunchMigration.migrate(store, logger)
        store.putBoolean("show_carbs_button", true)
        store.putBoolean("show_wizard_button", false)
        store.putBoolean("show_cgm_button", true)
        KusiQuickLaunchMigration.migrate(store, logger)
        assertThat(store.contains(new)).isFalse()
        assertThat(store.contains(done)).isFalse()
    }

    @Test fun `accepted limit - a fresh install that has changed all four Treatments-sheet switches is taken for a 3_4 store, once`() {
        // Pins the documented limit (KDoc "Accepted limit", KUSI_PATCHES): the store then looks like a 3.4 store, because
        // the port never writes the stock toolbar. The switches that are on go onto the toolbar once; after that, the flag
        // keeps a later change of the toolbar or of the switches from being overwritten.
        val store = migrated(emptyMap())
        store.putBoolean("show_treatment_button", true)
        store.putBoolean("show_insulin_button", false)
        store.putBoolean("show_carbs_button", true)
        KusiQuickLaunchMigration.migrate(store, logger)
        assertThat(store.contains(new)).isFalse()
        store.putBoolean("show_wizard_button", false)
        KusiQuickLaunchMigration.migrate(store, logger)
        assertThat(store.getAll()[new]).isEqualTo("""[{"type":"treatment"},{"type":"carbs"},{"type":"quick_launch_config"}]""")
        assertThat(store.getAll()[done]).isEqualTo(true)
        val own = """[{"type":"quick_launch_config"}]"""
        store.putString(new, own)
        store.putBoolean("show_wizard_button", true)
        KusiQuickLaunchMigration.migrate(store, logger)
        assertThat(store.getAll()[new]).isEqualTo(own)
    }

    @Test fun `a store with some of the switches but not all four - one debug line naming the missing ones, nothing written`() {
        val store = migrated(mapOf("show_insulin_button" to true, "show_cgm_button" to false))
        assertThat(store.getAll()).containsExactly("show_insulin_button", true, "show_cgm_button", false)
        val line = argumentCaptor<String>()
        verify(logger, times(1)).debug(eq(LTag.CORE), line.capture())
        assertThat(line.firstValue).isEqualTo(
            "KUSI: quick-launch: not a 3.4 store (missing show_treatment_button, show_carbs_button, show_wizard_button), the toolbar is left at the port's default"
        )
        verify(logger, never()).info(any<LTag>(), any<String>())
    }

    @Test fun `a store with all four switches gets no 'not a 3_4 store' line`() {
        migrated(ownerFlags)
        verify(logger, never()).debug(any<LTag>(), any<String>())
    }

    @Test fun `a 3_4 store of a client (no CGM and calibration switches) is taken`() {
        val store = migrated(ownerFlags - "show_cgm_button" - "show_calibration_button")
        assertThat(store.getAll()[new]).isEqualTo(ownerToolbar)
    }

    @Test fun `a store without one of the four switches 3_4 always stored is not taken`() {
        for (missing in KusiQuickLaunchMigration.SIGNATURE) {
            val store = migrated(ownerFlags - missing)
            assertThat(store.contains(new)).isFalse()
            assertThat(store.contains(done)).isFalse()
        }
    }

    @Test fun `a switch that is not on or off counts as off, with a warning`() {
        val store = migrated(ownerFlags + ("show_carbs_button" to 1) + ("show_wizard_button" to "yes"))
        assertThat(store.getAll()[new]).isEqualTo("""[{"type":"insulin"},{"type":"quick_launch_config"}]""")
        val line = argumentCaptor<String>()
        verify(logger, times(1)).warn(eq(LTag.CORE), line.capture())
        assertThat(line.firstValue).contains("'show_carbs_button' (Int)")
        assertThat(line.firstValue).contains("'show_wizard_button' (String)")
    }

    // ----- once, and never over a toolbar set by the owner -----

    @Test fun `a toolbar set already is left as it is`() {
        val own = """[{"type":"carbs"},{"type":"quick_launch_config"}]"""
        val store = migrated(ownerFlags + (new to own))
        assertThat(store.getAll()[new]).isEqualTo(own)
        assertThat(store.getAll()[done]).isEqualTo(true)
    }

    @Test fun `a toolbar set already, even empty, is left as it is`() {
        val store = migrated(ownerFlags + (new to ""))
        assertThat(store.getAll()[new]).isEqualTo("")
    }

    @Test fun `it runs once - a later change of the toolbar is not overwritten on the next start`() {
        val store = migrated(ownerFlags)
        assertThat(store.getAll()[new]).isEqualTo(ownerToolbar)
        val changed = """[{"type":"bolus_wizard"},{"type":"quick_launch_config"}]"""
        store.putString(new, changed)
        KusiQuickLaunchMigration.migrate(store, logger)
        assertThat(store.getAll()[new]).isEqualTo(changed)
    }

    @Test fun `it runs once - a toolbar removed later is not written again`() {
        val store = migrated(ownerFlags)
        store.remove(new)
        KusiQuickLaunchMigration.migrate(store, logger)
        assertThat(store.contains(new)).isFalse()
    }

    @Test fun `a second run changes nothing and logs nothing`() {
        val store = migrated(ownerFlags)
        val first = store.getAll()
        val second = mock<AAPSLogger>()
        KusiQuickLaunchMigration.migrate(store, second)
        assertThat(store.getAll()).isEqualTo(first)
        verify(second, never()).info(any<LTag>(), any<String>())
    }

    @Test fun `a settings file of this build (done flag as text) is left alone`() {
        val store = migrated(ownerFlags.mapValues { it.value.toString() } + (done to "true"))
        assertThat(store.contains(new)).isFalse()
    }

    // ----- an error never stops the app from starting -----

    /** A store holding the owner's switches and nothing of the port, every call the migration makes stubbed. */
    private fun storeWithOwnerFlags(): KeyValueStore = mock<KeyValueStore>().also {
        whenever(it.contains(done)).thenReturn(false)
        whenever(it.getAll()).thenReturn(ownerFlags)
    }

    private fun verifyOneErrorLogged() {
        verify(logger, times(1)).error(eq(LTag.CORE), any<String>(), any<Throwable>())
    }

    @Test fun `a store that fails on asking for the done flag - returns normally, logs the error, nothing written`() {
        val store = mock<KeyValueStore>()
        whenever(store.contains(done)).thenThrow(IllegalStateException("made-up error"))
        KusiQuickLaunchMigration.migrate(store, logger)
        verify(store, never()).putString(any(), any())
        verifyOneErrorLogged()
    }

    @Test fun `a store that fails on reading - returns normally, logs the error, nothing written (tried again next start)`() {
        val store = storeWithOwnerFlags()
        whenever(store.getAll()).thenThrow(IllegalStateException("made-up read error"))
        KusiQuickLaunchMigration.migrate(store, logger)
        verify(store, never()).putBoolean(any(), any())
        verify(store, never()).putString(any(), any())
        verifyOneErrorLogged()
    }

    @Test fun `a store that fails on writing the toolbar - returns normally, logs the error, the done flag is set`() {
        val store = storeWithOwnerFlags()
        doThrow(IllegalStateException("made-up write error")).whenever(store).putString(eq(new), any())
        KusiQuickLaunchMigration.migrate(store, logger)
        verify(store).putBoolean(done, true)
        verifyOneErrorLogged()
    }

    @Test fun `a store that fails on writing the done flag - returns normally, logs the error`() {
        val store = storeWithOwnerFlags()
        doThrow(IllegalStateException("made-up write error")).whenever(store).putBoolean(eq(done), any())
        KusiQuickLaunchMigration.migrate(store, logger)
        verifyOneErrorLogged()
    }

    @Test fun `the stubbed store converts normally when nothing fails - the error tests test the error, not the stubs`() {
        val store = storeWithOwnerFlags()
        KusiQuickLaunchMigration.migrate(store, logger)
        verify(store).putString(new, ownerToolbar)
        verify(store).putBoolean(done, true)
        verify(logger, never()).error(any<LTag>(), any<String>(), any<Throwable>())
    }

    // ----- the whole way -----

    @Test fun `the whole way on an update in place - migrations at the start, then what Preferences hands the toolbar`() = runTest {
        val store = FileKeyValueStore(ownerFlags + mapOf("simple_mode" to false, "smbmaxminutes" to 240))
        preferenceMigrations().migrate(store)
        val prefs = preferences(store)
        assertThat(prefs.get(StringNonKey.QuickLaunchActions)).isEqualTo(ownerToolbar)
        assertThat(prefs.get(KusiQuickLaunchBooleanNonKey.Migrated)).isTrue()
        // the Treatments sheet reads the switches as before
        assertThat(prefs.get(BooleanKey.OverviewShowInsulinButton)).isTrue()
        assertThat(prefs.get(BooleanKey.OverviewShowCarbsButton)).isTrue()
        assertThat(prefs.get(BooleanKey.OverviewShowWizardButton)).isTrue()
        assertThat(prefs.get(BooleanKey.OverviewShowTreatmentButton)).isFalse()
        assertThat(store.getAll()["smbmaxminutes"]).isEqualTo(240)
    }

    @Test fun `the whole way, second start - the migrations leave the toolbar the owner changed`() = runTest {
        val store = FileKeyValueStore(ownerFlags + mapOf("simple_mode" to false))
        preferenceMigrations().migrate(store)
        val changed = """[{"type":"carbs"},{"type":"quick_launch_config"}]"""
        preferences(store).put(StringNonKey.QuickLaunchActions, changed)
        preferenceMigrations().migrate(store)
        assertThat(preferences(store).get(StringNonKey.QuickLaunchActions)).isEqualTo(changed)
    }

    @Test fun `the whole way on an import of a 3_4 export file, where every value is text`() = runTest {
        val store = FileKeyValueStore(ownerFlags.mapValues { it.value.toString() } + ("simple_mode" to "false"))
        preferenceMigrations().migrate(store)
        assertThat(store.asTextMap()[new]).isEqualTo(ownerToolbar)
    }

    @Test fun `the whole way on a fresh install - the stock toolbar, an empty store stays empty`() = runTest {
        val store = FileKeyValueStore(emptyMap())
        preferenceMigrations().migrate(store)
        assertThat(store.getAll()).isEmpty()
        assertThat(preferences(store).get(StringNonKey.QuickLaunchActions)).isEqualTo(StringNonKey.QuickLaunchActions.defaultValue)
    }

    @Test fun `the done flag and the toolbar are registered and exported`() {
        val prefs = preferences(FileKeyValueStore(mapOf(new to ownerToolbar, done to true)))
        assertThat(prefs.isExportableKey(done)).isTrue()
        assertThat(prefs.isExportableKey(new)).isTrue()
    }
}
