# DOSING review, round 7: kusi widget starts with the 3.4 widget's quick-bolus amounts

**What.** A kusi home widget ("AAPS kusi") that has no settings of its own now takes the glass tint, the dark
glass flag and the two quick-bolus amounts of the owner's 3.4 widget instead of the 4.x defaults (0.5 U and 1.0 U).
`KusiWidgetInheritance` reads them once from the old plain settings file that 4.x keeps after moving the settings
into its encrypted store (`appwidget_<id>`, `appwidget_use_black_<id>`, `widget_bolus1_cu_<id>`,
`widget_bolus2_cu_<id>` of the highest 3.4 widget id that has a tint or an amount) and stores them as
`inherited_*` in the kusi widget file. `KusiWidgetPrefs` answers with them for a widget id without its own value.
A value set in the kusi configuration screen is stored under the widget id and wins. Nothing is written to the AAPS
settings, the old file or the stock widget.

**Why.** After the in-place update the placed 3.4 widget becomes the stock 4.x widget, and the kusi widget is
placed again with a new widget id. Without this it would show the 4.x defaults, not the amounts the owner used.

**Why no dose can follow from it.**

- The quick bolus is off in the real build (`kusi.widget.quickBolus` not set: `KusiWidgets.QUICK_BOLUS_ENABLED`
  is false). The widget then shows no amount buttons, `WidgetBolusActivity` refuses at once with `NOT_SUPPORTED`,
  and `WidgetBolusFlow.prepare` / `commit` reject without reaching the pump.
- With the quick bolus on, an amount is only a button label until the user taps it. Every tap goes through the
  unchanged path: the app and bolus protection prompts, the kusi locks on fresh data (`WidgetLogic.bolusBlock`:
  screen locked, pump not ready, suspended or paused, bolus running, no or stale BG, low, a bolus in the last
  minute, amount outside 0.05..3.0 U, amount constrained to 0), the
  bolus constraints (`ConstraintsChecker.applyBolusConstraints`, then again in `BatchExecutor.prepare`), flooring
  to the pump's bolus step, the confirmation screen that shows the requested amount and the amount after the
  constraints, a re-check after OK, then `BatchExecutor.commit`. None of this was changed.
- An inherited amount is only used when it is inside 0.05..3.0 U, the range of the configuration slider and of
  `bolusBlock`. Outside it is dropped, when stored and again when read, and the 4.x default applies. It is never
  clamped, so a button never shows an amount nobody chose. A widget's own value is returned as before (unchanged
  behaviour; the slider only stores amounts in range, and `bolusBlock` refuses any other).
- The amounts are the ones the owner set and confirmed with in 3.4. The 3.4 range was the same (0.05..3.0 U,
  0.05 U steps), so a value that was valid there is valid here.

**Not changed.** Dosing math, SMB/AutoISF logic, limits, targets, loop timing, the bolus flow, the stock widget and
its keys, the AAPS settings.

**Tests.** `KusiWidgetInheritanceTest` (Robolectric, made-up values): inheritance, highest id, no mixing of two
widgets, precedence of a widget's own value, delete, once only, no old file, out-of-range amounts give the 4.x
default (also when the kusi file itself holds one), the old file is only read. `WidgetBolusFlowTest` and
`KusiWidgetPortTest` (quick-bolus defaults, `INVALID_AMOUNT` above 3.0 U) unchanged and green.

**Revert.** In code: revert the commit "DOSING: Start a new kusi widget with the 3.4 widget's tint and quick-bolus
amounts". That removes `KusiWidgetInheritance`, the `init` block in `KusiWidgetPrefs` and the `inherited_*` fallbacks
in `opacity`, `useBlack` and `fallbackBolusCu`, so every widget without its own value gets the plain 4.x defaults
again. Removing only the `init` block is not enough once the inheritance has run: the `inherited_*` keys it stored
stay in the `kusi_widgets` file, and the fallbacks keep returning them. (Deleting those keys from the file would also
work, but the release build gives no way to do that short of clearing the app data, which must not be done.)
Without a new build: move the amount sliders in the widget's configuration screen (long-press the widget > widget
settings). A value set there is stored for that widget and wins over the inherited one. The sliders are only shown
when the quick bolus is built in; without it the amounts are not used at all.
