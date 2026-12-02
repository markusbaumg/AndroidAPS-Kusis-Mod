package app.aaps.wear.watchfaces.common

import java.util.Locale

/**
 * The bolus ball's "+0,5" (Halo draws it every frame), built by [FaceState.bolusAmountText] only when the amount or the
 * watch locale changes. Keyed on the locale too: a cache keyed on the amount alone kept "+0,5" after the watch switched
 * to a locale with a dot (English: "+0.5"; de-CH has the comma too since KUSI WA11) until the face was recreated.
 */
class BolusAmountText {

    private var amount = Double.NaN
    private var locale: Locale? = null
    private var text = ""

    fun of(amount: Double, locale: Locale = Locale.getDefault()): String {
        if (amount != this.amount || locale != this.locale) {
            this.amount = amount
            this.locale = locale
            text = FaceState.bolusAmountText(amount, locale)
        }
        return text
    }
}
