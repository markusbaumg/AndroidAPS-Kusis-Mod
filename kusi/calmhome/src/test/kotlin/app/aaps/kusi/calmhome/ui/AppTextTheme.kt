package app.aaps.kusi.calmhome.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import app.aaps.core.ui.compose.noFontPaddingPlatformStyle
import app.aaps.core.ui.compose.withoutFontPadding

/**
 * The text setup Calm home gets on the phone (build 1608 review): the app wraps it in `AapsTheme`, whose Material 3
 * theme makes the bare `Text` draw with `bodyLarge` (0,5 sp tracking, 24 sp line height) without font padding. The
 * Robolectric renders without it never showed that the bottom row measured its labels without the tracking ("Full AAPS"
 * cut on the S24). [tracking]: extra letter spacing on top, a stand-in for a wider system font such as Samsung's
 * ([WIDER_FONT]: about 10 % of a glyph's width more per letter).
 */
@Composable
internal fun AppTextTheme(tracking: TextUnit = TextUnit.Unspecified, content: @Composable () -> Unit) {
    MaterialTheme(typography = Typography().withoutFontPadding()) {
        val app = LocalTextStyle.current.copy(
            platformStyle = noFontPaddingPlatformStyle(),
            lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None)
        )
        CompositionLocalProvider(LocalTextStyle provides if (tracking == TextUnit.Unspecified) app else app.copy(letterSpacing = tracking), content = content)
    }
}

/** The theme's 0,5 sp at 13 sp (0,04 em) plus about 10 % of an average glyph (0,055 em): a wider phone font */
internal val WIDER_FONT: TextUnit = 0.1.em
