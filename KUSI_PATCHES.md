# KUSI patches: core touches of the kusi 4.x line

Every place where a file of the port (blaqone/aaps4-autoisf, AAPS 4.0.0) carries kusi code. Everything else kusi
lives in new files. Each hook is marked `// KUSI: <topic>` (XML `<!-- KUSI: <topic> -->`); on a port update, re-apply
these rows and run the guarding tests.

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `wear/src/main/AndroidManifest.xml` | `<application>`: block "KUSI: watch faces (begin/end)" | manifest entries | Declares the Halo, Glass and Orbit face services (same class names as in 3.4.2.6, so a selected face survives the in-place update), `QuickBolusActivity` and `KusiFaceSettingsActivity` (both not exported) | `wear` `KusiWiringTest` (manifest tests), `KusiFacesTest` |
| `wear/src/main/kotlin/app/aaps/wear/comm/DataHandlerWear.kt` | `triggerComplicationUpdates()` loop | one call | KUSI: active complications. Only complication data sources bound on a face are asked to update (port of 3.4 ee9238a811, battery: 4.x already refreshes once per sync instead of twice, but still asks all 23 data sources each time, also while a native kusi face that binds none is active). The list itself stays stock: a class added to it must register through the base class callbacks below, or it is never refreshed by a sync | `ActiveComplicationsTest`, `ActiveComplicationsWiringTest` (every listed class inherits the three registering callbacks unchanged; activate/deactivate changes `boundOnly`), `KusiWiringTest` (hook present) |
| `wear/src/main/kotlin/app/aaps/wear/complications/ModernBaseComplicationProviderService.kt` | `onComplicationActivated`, `onComplicationDeactivated` (new overrides), `onComplicationRequest` (one line) | two overrides + one call | KUSI: active complications. Data sources record their bound instances in `ActiveComplications` (each request also registers, so complications bound before the update are found within one update period). Note: stock `CwfFaceComplication` overrides all three without `super`, so it never registers; it is not in the refresh list (own pipeline) | `ActiveComplicationsTest`, `ActiveComplicationsWiringTest`, `KusiWiringTest` (hook present) |
| `wear/src/main/kotlin/app/aaps/wear/interaction/ConfigurationActivity.kt` | `createPreferenceFragment()` first line | one call | KUSI: watch faces. The system's face editor (long press) opens the kusi settings screen of a kusi face | `KusiFaceSettingsTest`, `KusiWiringTest` (hook present) |
| `wear/src/main/kotlin/app/aaps/wear/interaction/menus/PreferenceMenuActivity.kt` | `provideElements()` one line, `doAction()` `else` branch | two calls | KUSI: watch faces. The AAPS settings menu shows a row for the active kusi face and opens its settings | `KusiFaceSettingsTest`, `KusiFacesTest`, `KusiWiringTest` (hooks present) |

Not a core touch (new files only, listed for completeness):
- DI: `wear/src/main/kotlin/app/aaps/wear/kusi/KusiWearMemberInjectors.kt` contributes the member injectors of the
  three faces and `QuickBolusActivity` to the wear graph (`@ContributesTo(AppScope::class)`); the stock
  `WearMemberInjectors` is untouched. Guarded by `KusiWiringTest`.
- Base class: `wear/src/main/kotlin/app/aaps/wear/watchfaces/common/KusiWatchFace.kt` is the 3.4 kusi
  `utils/WatchFace.kt` (stock bridge plus `isLiveRender`, `isHeadless`, `latestEpochMillis`, offline render entry
  points) as its own class, because the renderer of the stock 4.x `utils/WatchFace` is private.
- Resources: own files only (`strings_face*.xml`, `strings_halo.xml`, `strings_glass_orbit.xml`,
  `strings_glass_status_short.xml`, `values-de/*`, `xml/watch_face_configuration_{halo,glass,orbit}.xml`,
  `layout/kusi_preference_multiline.xml`, `drawable/watchface_{halo,glass,orbit}.png`). `strings.xml` and the stock
  `preference_material_multiline.xml` stay stock.

Deliberately left stock (no core touch):
- `wear/src/main/res/layout/preference_material_multiline.xml`: the 3.4 kusi build added `@android:id/widget_frame` to
  this shared row, so the checkbox of every two-state preference showed on all watch settings screens. The port gives
  the widget frame only to the kusi face screens (`kusi_preference_multiline.xml`). On the stock screens (Display,
  Interface, Graph, Others, the stock faces) the checkbox box stays invisible; their state is still shown as the
  "An"/"Aus" summary (every stock two-state preference there has `summaryOn`/`summaryOff`) and a tap toggles it.
  Changing the stock layout is an owner decision (see the track report).
- `EventData.Status` (phone-watch contract): no `lastLoopRunAt`. The faces use the stock `openApsStatus` fallback, see
  below.

Data contract fallbacks of the kusi faces (no core touch, but behaviour an AAPS update can change):
- Loop age: the stock 4.x phone sends `Status.openApsStatus` = `loop.lastRun.lastTBREnact`, and -1 when it is 0.
  `LoopPlugin` resets it to 0 at the start of every loop run and sets it only when the run asks for a temp basal or
  SMB (the temp basal step succeeding), so -1 follows every run that changes nothing, every open-loop run, and a phone
  app start until the first such change. The three faces keep the last valid time in
  `watchfaces/common/LoopTimeMemory.kt` (persisted, key `halo_last_loop_enact`, shared) and age it with the wider
  legacy limits (WARN 13′, BAD 20′; the 3.4 kusi `lastLoopRunAt` allowed 6′ / 15′). Consequences: a stalled loop turns
  red 20′ after the last enact; a long run of loop runs that change nothing can show amber from 13′ while the loop
  runs; open loop shows "Offen" (no age alarm); a watch that never received a valid time shows grey "--" until the
  first enact. Guarded by `LoopTimeMemoryTest` and `KusiLoopAgeFaceTest` (real faces, -1 statuses after an enact,
  loop stop, recreation, open loop). If the contract gets `lastLoopRunAt` (at the END of `Status`), the
  member takes over from the `Contract4x.kt` extension of that name by itself (a member shadows an extension; then
  delete the shadowed extension), and the faces switch to the real run time and the 6′ / 15′ limits.
- Loop mode: from `Status.loopMode` (`Contract4x.loopMode`); CLOSED, OPEN, LGS map to themselves, every other mode is
  UNKNOWN; "loop off" comes from `Status.externalStatus` (the phone's "disabled" line ending in a newline).
