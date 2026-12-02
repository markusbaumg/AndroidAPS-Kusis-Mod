package app.aaps.wear.watchfaces.common

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * The Halo ball's amount text follows the watch locale without a face restart (r8 review): de-DE writes "+0,5",
 * English "+0.5". Before r8 the cache was keyed on the amount only, so the second call below still returned "+0,5".
 * KUSI WA11: de-CH writes the comma too (its CLDR data has a dot, the kusi screens a comma in German).
 */
class BolusAmountTextTest {

    @Test
    fun `follows a locale change for the same amount`() {
        val text = BolusAmountText()
        assertThat(text.of(0.5, Locale.GERMANY)).isEqualTo("+0,5")
        assertThat(text.of(0.5, Locale.ENGLISH)).isEqualTo("+0.5")
        assertThat(text.of(0.5, Locale.GERMANY)).isEqualTo("+0,5")
        assertThat(text.of(1.0, Locale.ENGLISH)).isEqualTo("+1.0")
        // KUSI WA11: de-CH with the comma
        assertThat(text.of(1.0, Locale.forLanguageTag("de-CH"))).isEqualTo("+1,0")
    }

    @Test
    fun `builds the text once while nothing changes`() {
        val text = BolusAmountText()
        val first = text.of(0.5, Locale.GERMANY)
        assertThat(text.of(0.5, Locale.GERMANY)).isSameInstanceAs(first)
    }

    @Test
    fun `defaults to the watch locale`() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            assertThat(BolusAmountText().of(0.5)).isEqualTo("+0.5")
            Locale.setDefault(Locale.forLanguageTag("de-CH"))
            assertThat(BolusAmountText().of(0.5)).isEqualTo("+0,5") // KUSI WA11
        } finally {
            Locale.setDefault(saved)
        }
    }
}
