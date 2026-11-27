package app.aaps.kusi.widget

/**
 * KUSI: test app. The "AAPS 4 Test" build shows the string `kusi_widget_badge` ("TEST") in front of the profile name of
 * the home widget, in this orange, so a placed test widget (virtual pump, virtual IOB) cannot be taken for the real one.
 * In the real build the string is empty and nothing is shown.
 */
internal object KusiWidgetBadge {

    const val COLOR: Int = 0xFFFF9800.toInt()
}
