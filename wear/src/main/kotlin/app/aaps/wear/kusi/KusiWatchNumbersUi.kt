package app.aaps.wear.kusi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration

/**
 * KUSI WA11: the decimal separator for the watch's Compose screens that kusi hooks (the confirm pages, the number
 * inputs): [KusiWatchNumbers.separator] of the screen's locale, so the stock NumberFormat writes "0,50" in German (de-CH
 * too) like the kusi texts beside it. Pass it to NumberFormat.format(value, separator). Display only.
 */
@Composable
@ReadOnlyComposable
fun kusiDecimalSeparator(): Char = KusiWatchNumbers.separator(LocalConfiguration.current.locales[0])

/** [text] (a stock string with a "%.1f" number, e.g. "COB (12.5 g)") with [kusiDecimalSeparator]. */
@Composable
@ReadOnlyComposable
fun kusiDecimals(text: String): String = KusiWatchNumbers.decimals(text, LocalConfiguration.current.locales[0])
