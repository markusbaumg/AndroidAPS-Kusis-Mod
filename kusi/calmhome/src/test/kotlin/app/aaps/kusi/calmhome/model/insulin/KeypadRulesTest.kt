package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.insulin.KeypadRules.Field
import app.aaps.kusi.calmhome.model.insulin.KeypadRules.Key
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** FINAL_SPEC §3.1: the field shows exactly what goes in; a key that would change the meaning is refused, never clamped */
class KeypadRulesTest {

    private fun type(field: Field, keys: String, decimals: Int = 2): String =
        keys.fold("") { text, ch ->
            val key = when (ch) {
                ','  -> Key.Sep
                '<'  -> Key.Back
                'C'  -> Key.Clear
                else -> Key.Digit(ch.digitToInt())
            }
            KeypadRules.apply(field, text, key, decimals).text
        }

    @Test
    fun `carbs take three whole digits and no comma`() {
        assertThat(type(Field.CARBS, "45")).isEqualTo("45")
        assertThat(type(Field.CARBS, "1234")).isEqualTo("123")
        assertThat(type(Field.CARBS, "4,5")).isEqualTo("45")
        assertThat(KeypadRules.apply(Field.CARBS, "4", Key.Sep).accepted).isFalse()
    }

    @Test
    fun `a leading zero never turns 05 into 5 silently, carbs replace it`() {
        assertThat(type(Field.CARBS, "05")).isEqualTo("5")
        assertThat(type(Field.CARBS, "00")).isEqualTo("0")
        assertThat(type(Field.INSULIN, "05")).isEqualTo("0")
        assertThat(type(Field.INSULIN, "0,5")).isEqualTo("0,5")
        assertThat(type(Field.PEN, "05")).isEqualTo("0")
        assertThat(type(Field.FINGERSTICK_MGDL, "0")).isEqualTo("")
    }

    @Test
    fun `insulin decimals follow the pump step, the pen always two`() {
        assertThat(type(Field.INSULIN, "1,255", decimals = 2)).isEqualTo("1,25")
        assertThat(type(Field.INSULIN, "1,25", decimals = 1)).isEqualTo("1,2")
        assertThat(type(Field.INSULIN, "1,2", decimals = 0)).isEqualTo("12")
        assertThat(type(Field.PEN, "12,345")).isEqualTo("12,34")
        assertThat(type(Field.PEN, "123")).isEqualTo("12")
    }

    @Test
    fun `mmol takes one decimal, mg per dL three digits`() {
        assertThat(type(Field.FINGERSTICK_MMOL, "8,05")).isEqualTo("8,0")
        assertThat(type(Field.FINGERSTICK_MMOL, "123")).isEqualTo("12")
        assertThat(type(Field.FINGERSTICK_MGDL, "1445")).isEqualTo("144")
        assertThat(type(Field.FINGERSTICK_MGDL, "1,4")).isEqualTo("14")
    }

    @Test
    fun `a comma first reads 0 comma, a second comma is refused`() {
        assertThat(type(Field.PEN, ",5")).isEqualTo("0,5")
        assertThat(type(Field.PEN, "1,,5")).isEqualTo("1,5")
    }

    @Test
    fun `back and clear`() {
        assertThat(type(Field.PEN, "12<")).isEqualTo("1")
        assertThat(type(Field.PEN, "12C")).isEqualTo("")
        assertThat(KeypadRules.apply(Field.PEN, "", Key.Back).accepted).isFalse()
    }

    @Test
    fun `decimals from the bolus step`() {
        assertThat(KeypadRules.decimalsFor(0.05)).isEqualTo(2)
        assertThat(KeypadRules.decimalsFor(0.1)).isEqualTo(1)
        assertThat(KeypadRules.decimalsFor(1.0)).isEqualTo(0)
        assertThat(KeypadRules.decimalsFor(0.025)).isEqualTo(3)
        assertThat(KeypadRules.decimalsFor(0.0)).isEqualTo(2)
    }

    @Test
    fun `parse reads comma, dot and a trailing comma`() {
        assertThat(KeypadRules.parse("4,5")).isEqualTo(4.5)
        assertThat(KeypadRules.parse("4.5")).isEqualTo(4.5)
        assertThat(KeypadRules.parse("4,")).isEqualTo(4.0)
        assertThat(KeypadRules.parse("")).isNull()
        assertThat(KeypadRules.parseInt("45")).isEqualTo(45)
        assertThat(KeypadRules.parseInt("")).isNull()
    }
}
