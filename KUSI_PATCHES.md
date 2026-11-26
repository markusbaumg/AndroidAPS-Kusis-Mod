# KUSI patches: core touches of the kusi 4.x line

Every place where a file of the port (blaqone/aaps4-autoisf, AAPS 4.0.0) carries kusi code. Everything else kusi
lives in new files. Each hook is marked `// KUSI: <topic>` (XML `<!-- KUSI: <topic> -->`); on a port update, re-apply
these rows and run the guarding tests.

| File | Symbol | Kind | Why | Guarding test |
|---|---|---|---|---|
| `wear/src/main/AndroidManifest.xml` | `<application>`: block "KUSI: watch faces (begin/end)" | manifest entries | Declares the Halo, Glass and Orbit face services (same class names as in 3.4.2.6, so a selected face survives the in-place update), `QuickBolusActivity` and `KusiFaceSettingsActivity` (both not exported) | `wear` `KusiWiringTest` (manifest tests), `KusiFacesTest` |
| `wear/src/main/kotlin/app/aaps/wear/comm/DataHandlerWear.kt` | `triggerComplicationUpdates()` loop | one call | KUSI: active complications. Only complication data sources bound on a face are asked to update (port of 3.4 ee9238a811, battery: 4.x already refreshes once per sync instead of twice, but still asks all 23 data sources each time, also while a native kusi face that binds none is active) | `ActiveComplicationsTest`, `KusiWiringTest` (hook present) |
| `wear/src/main/kotlin/app/aaps/wear/complications/ModernBaseComplicationProviderService.kt` | `onComplicationActivated`, `onComplicationDeactivated` (new overrides), `onComplicationRequest` (one line) | two overrides + one call | KUSI: active complications. Data sources record their bound instances in `ActiveComplications` (each request also registers, so complications bound before the update are found within one update period) | `ActiveComplicationsTest`, `KusiWiringTest` (hook present) |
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
