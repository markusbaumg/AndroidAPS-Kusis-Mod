package app.aaps.core.keys.kusi

import app.aaps.core.keys.UnitType
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** KUSI: the "keep history" setting, see [KusiHistoryIntKey]. */
class KusiHistoryKeysTest {

    @Test
    fun `the default is the 186 days of stock AAPS 4, so nothing changes unless it is set`() {
        assertThat(KusiHistoryIntKey.KeepDays.defaultValue).isEqualTo(186)
        assertThat(KusiHistoryIntKey.KeepDays.defaultValue).isEqualTo(6 * 31)
    }

    @Test
    fun `the limits are 16 to 186 days`() {
        assertThat(KusiHistoryIntKey.KeepDays.min).isEqualTo(16)
        assertThat(KusiHistoryIntKey.KeepDays.max).isEqualTo(186)
    }

    @Test
    fun `name, unit and simple mode rule`() {
        assertThat(KusiHistoryIntKey.KeepDays.key).isEqualTo("kusi_history_keep_days")
        assertThat(KusiHistoryIntKey.KeepDays.unitType).isEqualTo(UnitType.DAYS)
        // simple mode gives the stock 186 days, as the 3.4 key gave its default there
        assertThat(KusiHistoryIntKey.KeepDays.defaultedBySM).isTrue()
        assertThat(KusiHistoryIntKey.KeepDays.exportable).isTrue()
        assertThat(KusiHistoryIntKey.KeepDays.sync).isNull()
    }

    @Test
    fun `the days of the last pass are state of this phone and not exported`() {
        assertThat(KusiHistoryIntNonKey.LastKeepDays.key).isEqualTo("kusi_history_last_keep_days")
        assertThat(KusiHistoryIntNonKey.LastKeepDays.defaultValue).isEqualTo(0)
        assertThat(KusiHistoryIntNonKey.LastKeepDays.exportable).isFalse()
    }
}
