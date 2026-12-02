package app.aaps.kusi.dbexport

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ExportNamesTest {

    private val zurich = ZoneId.of("Europe/Zurich")

    @Test
    fun `the file name is the local time`() {
        val t = LocalDateTime.of(2026, 12, 2, 1, 30, 12).atZone(zurich).toInstant().toEpochMilli()
        assertThat(ExportNames.fileName(t, zurich)).isEqualTo("androidaps-2026-12-02_013012.db")
        assertThat(ExportNames.partName("androidaps-2026-12-02_013012.db")).isEqualTo("androidaps-2026-12-02_013012.db.part")
        assertThat(ExportNames.isCopy(ExportNames.fileName(t, zurich))).isTrue()
    }

    private val foreign = listOf(
        "2026-12-01_120000_Full.json", "2026-12-01_120000_UserEntry.csv", "AAPS Halo.zip", "androidaps.db",
        "androidaps-2026-12-02.db", "androidaps-2026-12-02_013012.db.bak", "androidaps-2026-12-02_013012.DB", "my androidaps-2026-12-02_013012.db"
    )

    @Test
    fun `only exactly our names count`() {
        foreign.forEach { assertThat(ExportNames.isCopy(it)).isFalse(); assertThat(ExportNames.isPart(it)).isFalse() }
        assertThat(ExportNames.isPart("androidaps-2026-12-02_013012.db.part")).isTrue()
    }

    @Test
    fun `an export keeps the newest two copies and removes part files, nothing else`() {
        val copies = listOf("androidaps-2026-11-18_200000.db", "androidaps-2026-12-02_013012.db", "androidaps-2026-11-04_080000.db", "androidaps-2026-11-30_141500.db")
        val names = copies + foreign + "androidaps-2026-11-30_141500.db.part"
        assertThat(ExportNames.copies(names)).containsExactly(
            "androidaps-2026-12-02_013012.db", "androidaps-2026-11-30_141500.db", "androidaps-2026-11-18_200000.db", "androidaps-2026-11-04_080000.db"
        ).inOrder()
        assertThat(ExportNames.toPrune(names)).containsExactly(
            "androidaps-2026-11-18_200000.db", "androidaps-2026-11-04_080000.db", "androidaps-2026-11-30_141500.db.part"
        )
        assertThat(ExportNames.toDelete(names)).containsExactlyElementsIn(copies + "androidaps-2026-11-30_141500.db.part")
        assertThat(ExportNames.KEEP).isEqualTo(2)
    }
}
