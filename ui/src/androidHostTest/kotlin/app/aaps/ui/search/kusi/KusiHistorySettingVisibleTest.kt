package app.aaps.ui.search.kusi

import app.aaps.core.keys.IntKey
import app.aaps.core.keys.kusi.KusiHistoryIntKey
import app.aaps.ui.search.BuiltInSearchables
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

/** KUSI: the "keep history" setting is a row of the maintenance settings, after the stock rows. */
class KusiHistorySettingVisibleTest {

    @Test
    fun `the maintenance settings list the kusi history days`() {
        val items = BuiltInSearchables(mock(), mock(), mock(), mock()).maintenance.items
        assertThat(items).contains(KusiHistoryIntKey.KeepDays)
        assertThat(items.indexOf(KusiHistoryIntKey.KeepDays)).isEqualTo(items.indexOf(IntKey.MaintenanceLogsAmount) + 1)
    }
}
