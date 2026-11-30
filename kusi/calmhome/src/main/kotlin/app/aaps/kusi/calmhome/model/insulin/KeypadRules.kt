package app.aaps.kusi.calmhome.model.insulin

import java.math.BigDecimal

/**
 * KUSI: insulin flow (FINAL_SPEC §3.1, ENGINEERING_PLAN §5). The Calm keypad's input rules. The field shows exactly what
 * goes in: a key is accepted or refused, a value is never clamped here, and the front calls the stock view model only
 * with accepted values, so its own clamps never act silently. Range refusals (above max carbs, above max bolus) are the
 * screens' job; this object only decides what a key does to the text.
 *
 * The text uses [SEP] (Calm home's numbers always use the decimal comma); [parse] reads "," and ".".
 */
object KeypadRules {

    const val SEP = ','

    enum class Field {

        /** whole grams, up to 3 digits */
        CARBS,

        /** a pump amount: one separator, decimals up to the pump step's precision, up to 2 integer digits */
        INSULIN,

        /** a pen dose: one separator, up to 2 decimals and 2 integer digits */
        PEN,

        /** a fingerstick in mmol/L: up to 2 integer digits, 1 decimal */
        FINGERSTICK_MMOL,

        /** a fingerstick in mg/dL: whole numbers, up to 3 digits */
        FINGERSTICK_MGDL
    }

    sealed interface Key {
        data class Digit(val d: Int) : Key {

            init {
                require(d in 0..9)
            }
        }

        data object Sep : Key
        data object Back : Key
        data object Clear : Key
    }

    data class Edit(val text: String, val accepted: Boolean)

    /** The decimals a pump step allows: 0,05 → 2, 0,1 → 1, 0,025 → 3; at most 3 */
    fun decimalsFor(step: Double): Int =
        if (step <= 0.0 || step.isNaN()) 2 else BigDecimal(step.toString()).stripTrailingZeros().scale().coerceIn(0, 3)

    /** Whether the field takes a separator at all (the "," key replaces Clear only where it does) */
    fun hasSeparator(field: Field, insulinDecimals: Int = 2): Boolean = when (field) {
        Field.CARBS, Field.FINGERSTICK_MGDL -> false
        Field.INSULIN                       -> insulinDecimals > 0
        Field.PEN, Field.FINGERSTICK_MMOL   -> true
    }

    /**
     * What [key] does to [text] in [field]. [insulinDecimals] is [decimalsFor] of the pump step (INSULIN only).
     * A refused key leaves the text as it was (`accepted = false`).
     */
    fun apply(field: Field, text: String, key: Key, insulinDecimals: Int = 2): Edit {
        val refused = Edit(text, false)
        return when (key) {
            Key.Clear    -> Edit("", true)
            Key.Back     -> if (text.isEmpty()) refused else Edit(text.dropLast(1), true)
            Key.Sep      -> {
                if (!hasSeparator(field, insulinDecimals) || text.contains(SEP)) refused
                else Edit(if (text.isEmpty()) "0$SEP" else "$text$SEP", true)
            }
            is Key.Digit -> digit(field, text, key.d, insulinDecimals) ?: refused
        }
    }

    private fun digit(field: Field, text: String, d: Int, insulinDecimals: Int): Edit? {
        val next = text + d
        val sep = text.indexOf(SEP)
        val (maxInt, maxDec) = when (field) {
            Field.CARBS            -> 3 to 0
            Field.FINGERSTICK_MGDL -> 3 to 0
            Field.INSULIN          -> 2 to insulinDecimals
            Field.PEN              -> 2 to 2
            Field.FINGERSTICK_MMOL -> 2 to 1
        }
        if (sep >= 0) {
            // decimals
            return if (next.length - sep - 1 <= maxDec) Edit(next, true) else null
        }
        // integer part: after a leading 0 only the separator (so "05" cannot become 5)
        if (text == "0") return if (field == Field.CARBS && d != 0) Edit(d.toString(), true) else null
        if (text.isEmpty() && d == 0 && (field == Field.FINGERSTICK_MGDL)) return null
        return if (next.length <= maxInt) Edit(next, true) else null
    }

    /** The value of [text] ("," or "."), null when empty or not a number. A trailing separator reads as the integer */
    fun parse(text: String): Double? {
        if (text.isEmpty()) return null
        val t = text.replace(',', '.').let { if (it.endsWith('.')) it.dropLast(1) else it }
        return t.toDoubleOrNull()
    }

    /** Whole grams of a carbs field, null when empty */
    fun parseInt(text: String): Int? = text.takeIf { it.isNotEmpty() }?.toIntOrNull()
}
