package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.data.ComplicationData
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * KUSI WA11 + IF05: numbers and the insulin unit on the kusi watch screens, in the watch's language.
 *
 * - **Decimal separator** ([separator]): a comma in German, whatever the region. de-CH writes "0.5" in the platform's
 *   locale data, but the phone's kusi screens (Calm home, both widgets) write "0,5" in every language, and the owner
 *   wants the watch to match (WA11). Other languages keep their own separator.
 * - **The phone's strings** ([phoneText], [localize]): the phone formats BG, delta, IOB, basal and its confirm lines in
 *   the AAPS language. With AAPS in English on a German phone they arrive as "6.4", "+0.1", "Bolus: 0.50 U". The kusi
 *   faces, the quick-bolus picker and the confirm screen show them with the watch's separator ("6,4") and, in German,
 *   with AAPS's German unit word "IE" ("Bolus: 0,50 IE", "0,85 IE/h"). Words are left as the phone sent them.
 *
 * Display only, and conservative: a decimal point becomes a comma only between two digits, and a text that already
 * holds a comma between digits (a German phone, or an English thousands separator) is left as it is, so no number can
 * change its value ("1.0" never becomes "10", "1,234.5" never "1,234,5"). "U" becomes "IE" only directly after a number
 * (with or without a space) and never inside a word ("Uhr", "Units"). Nothing here is parsed back, sent or dosed.
 * Phone and watch are installed as a matched pair anyway; with an older phone nothing breaks.
 */
object KusiWatchNumbers {

    /** German in any region (de-CH, de-DE, de-AT): the language whose kusi strings say "IE". */
    fun german(locale: Locale): Boolean = locale.language == "de"

    /** The decimal separator of every number a kusi watch screen writes: ',' in German, else the locale's own. */
    fun separator(locale: Locale): Char = if (german(locale)) ',' else DecimalFormatSymbols.getInstance(locale).decimalSeparator

    /** [locale]'s symbols with the kusi [separator] (for DecimalFormat patterns). */
    fun symbols(locale: Locale): DecimalFormatSymbols = DecimalFormatSymbols.getInstance(locale).apply { decimalSeparator = separator(locale) }

    /** "%.1f" / "%.2f" of [value] with the kusi [separator] ("1,5" in German), for texts that used String.format(locale). */
    fun fixed(value: Double, decimals: Int, locale: Locale): String {
        val s = String.format(Locale.ROOT, "%.${decimals}f", value)
        val sep = separator(locale)
        return if (sep == '.') s else s.replace('.', sep)
    }

    private val DOT_DECIMAL = Regex("""(?<=\d)\.(?=\d)""")
    private val COMMA_DECIMAL = Regex("""\d,\d""")

    /** "U" right after a number ("0.50 U", "1.25U", "0.85U/h", "120U"), not the start of a word. */
    private val INSULIN_UNIT = Regex("""(?<=\d)([   ]?)U(?!\p{L})""")

    /** [s] from the phone with the watch's decimal separator; unchanged where that is a dot or [s] is ambiguous. */
    fun decimals(s: String, locale: Locale): String {
        if (separator(locale) != ',') return s
        if (!DOT_DECIMAL.containsMatchIn(s) || COMMA_DECIMAL.containsMatchIn(s)) return s
        return DOT_DECIMAL.replace(s, ",")
    }

    /** In German the insulin unit after a number reads "IE" ("0,85 U/h" -> "0,85 IE/h"); otherwise [s] unchanged. */
    fun units(s: String, locale: Locale): String = if (german(locale)) INSULIN_UNIT.replace(s, "$1IE") else s

    /** A phone string as the kusi watch screens show it: the watch's separator, and "IE" in German. */
    fun phoneText(s: String, locale: Locale): String = units(decimals(s, locale), locale)

    /**
     * The received data with the phone's display strings of BG and status (dataset 0, the one the kusi faces and the
     * quick-bolus picker draw) as [phoneText]. Times, levels, numbers and every other field are untouched; a watch in
     * English with an English phone gets [d] itself back.
     */
    fun localize(d: ComplicationData, locale: Locale): ComplicationData {
        if (separator(locale) != ',' && !german(locale)) return d
        val bg = d.bgData
        val st = d.statusData
        val newBg = bg.copy(
            sgvString = decimals(bg.sgvString, locale),
            delta = decimals(bg.delta, locale),
            deltaDetailed = decimals(bg.deltaDetailed, locale),
            avgDelta = decimals(bg.avgDelta, locale),
            avgDeltaDetailed = decimals(bg.avgDeltaDetailed, locale)
        )
        val newSt = st.copy(
            iobSum = phoneText(st.iobSum, locale),
            iobDetail = phoneText(st.iobDetail, locale),
            cob = decimals(st.cob, locale),
            currentBasal = phoneText(st.currentBasal, locale),
            bgi = decimals(st.bgi, locale),
            tempTarget = decimals(st.tempTarget, locale),
            reservoirString = phoneText(st.reservoirString, locale)
        )
        // SingleBg.equals compares only the time stamp and the colour: compare the display strings themselves
        val bgSame = newBg.sgvString == bg.sgvString && newBg.delta == bg.delta && newBg.deltaDetailed == bg.deltaDetailed &&
            newBg.avgDelta == bg.avgDelta && newBg.avgDeltaDetailed == bg.avgDeltaDetailed
        return if (bgSame && newSt == st) d else d.copy(bgData = newBg, statusData = newSt)
    }

    /** The phone's confirm lines (role, text) with [phoneText] applied to each text. */
    fun lines(lines: List<Pair<String, String>>, locale: Locale): List<Pair<String, String>> =
        lines.map { (role, text) -> role to phoneText(text, locale) }

    /**
     * The phone's plain confirm message (not lines) as the confirm screen shows it. Only the prime/fill confirm
     * ("Prime/Fill: 0.70 U", the one plain message that asks to confirm an insulin amount; its return command is
     * [EventData.ActionFillConfirmed]) gets [phoneText]. Every other message is shown as sent: the TDD and pump status
     * messages hold dotted dates ("01.12.") that [decimals] would turn into "01,12", and errors are the phone's words.
     * [actionKey] is only read to tell which message it is; the confirm screen sends it back unchanged.
     */
    fun confirmMessage(message: String, actionKey: String, locale: Locale): String {
        if (message.isEmpty() || actionKey.isEmpty() || (separator(locale) != ',' && !german(locale))) return message
        return if (EventData.deserialize(actionKey) is EventData.ActionFillConfirmed) phoneText(message, locale) else message
    }
}
