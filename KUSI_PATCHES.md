# KUSI patches: track phone-widgets

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-phone-widgets`. The kusi phone widgets live in
the new module `:kusi:widgets` (`kusi/widgets`, packages `app.aaps.kusi.widget*`). Core files only get the
hooks below, each marked `// KUSI: <topic>`. Every hook is an added line: `git diff a381cd9108 -- app settings.gradle`
shows additions only, no changed core line.

Ported from the kusi 3.4.2.6 build (AAPS 3.4.2.6 + AutoISF 3.2.1). Nothing here changes dosing math,
SMB/AutoISF logic, limits or loop timing. The quick bolus is compiled in but switched off
(`KusiWidgets.QUICK_BOLUS_ENABLED = false`).

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `settings.gradle` | `include ':kusi:widgets'` | build include, `// KUSI: phone widgets` | new module for the kusi home widget, the lock-screen widget, the quick-bolus confirmation and the wizard entry | `:kusi:widgets:testDebugUnitTest`, compile of `:app` |
| `app/build.gradle.kts` | `implementation(project(":kusi:widgets"))` | one dependency line, `// KUSI: phone widgets` | puts the module (classes, manifest entries, Metro contributions) into the app | `:app` `KusiWidgetsGraphTest` |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `@Inject lateinit var kusiWidgetWizard` | one DI field, `// KUSI: widget wizard` | the main activity reaches the armed calculator-pill request | `:app` `KusiWidgetsGraphTest` (hooks present), compile of `:app` |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `onCreate`: `kusiWidgetWizard.attach(this, savedInstanceState)` | one call, `// KUSI: widget wizard` | sees the first intent and every `onNewIntent` (listener), so only an armed `OPEN_WIZARD` intent from `WidgetWizardActivity` opens the wizard | `KusiWidgetsGraphTest` (hooks present) |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `refreshOnResume`: `kusiWidgetWizard.afterAppProtection(this, result, { navController }, ::handleNavigationRequest)` | one added call, its own line after the unchanged stock `if (result != GRANTED) { ... }` block in the callback of the APPLICATION protection, `// KUSI: widget wizard` | hands the protection result and the activity's own navigation (controller getter, its existing `handleNavigationRequest`) to kusi code. Granted: opens the bolus wizard once per armed tap through the stock `NavigationRequest.Element(ElementType.BOLUS_WIZARD)`, which asks the BOLUS authorization like the overview button; retries up to 3 s while `navController` is not built yet (cold start). Not granted: drops the armed tap. Never throws into the activity | `WidgetWizardTest`, `KusiWidgetPortTest` (`retryUntil`), `KusiWidgetsGraphTest` (hook present, after the unchanged stock block, no `else` added) |
| `app/src/test/kotlin/app/aaps/kusi/KusiWidgetsGraphTest.kt` | new test file | additive (new file in the `:app` tests) | guards the kusi member injectors in the real `AppRootGraph` (next to the stock widget injectors) and the three `ComposeMainActivity` hooks | itself (`:app:testFullDebugUnitTest --tests 'app.aaps.kusi.*'`) |

## Not a file edit, but a core behaviour change through DI

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `kusi/widgets/.../KusiWidgetUpdater.kt` | `@ContributesBinding(AppScope::class, replaces = [WidgetUpdaterImpl::class])` | Metro binding replacement | every `WidgetUpdater.update(from)` (MainApp minute tick and language change, `PostCalculationRunner`, stock `WidgetConfigureActivity`) first calls the stock `WidgetUpdaterImpl.update(from)` unchanged, on the caller's thread, then fans out to the kusi widgets on its own single thread (never on the loop workflow's thread, never throws into or blocks the caller) | `KusiWidgetUpdaterTest` (stock called exactly once per call with the same argument, before the kusi part; a throwing or blocked kusi part never reaches the caller), compile of `:app` (Metro fails on a duplicate `WidgetUpdater` binding) |
| `kusi/widgets/.../app/aaps/ui/widget/LockWidget.kt` | class `app.aaps.ui.widget.LockWidget` | kusi class in a core package name | the launcher and Good Lock LockStar store a placed widget by its component name: the 3.4 name keeps a placed lock-screen widget across the in-place update. No such class exists in 4.x `:ui` | `KusiWidgetPortTest` (component name), `KusiWidgetsGraphTest` (injector) |

## Resources and manifest

All kusi resources are new files in `kusi/widgets/src/main/res`, prefixed `kusi_` (3.4's `widget_layout` would
have silently overridden the stock 4.x `ui` layout of the same name in the resource merge). The receivers and
activities are declared in `kusi/widgets/src/main/AndroidManifest.xml`; the manifests of `:app` and `:ui` are not
edited. `WidgetBolusActivity` and `WidgetWizardActivity` are not exported and have no intent filter. The module
manifest also declares `HIDE_OVERLAY_WINDOWS` (used by `WidgetBolusActivity`), which `:app` already declares, so
the merged manifest keeps one entry; without it `:kusi:widgets:lintDebug` failed with `MissingPermission`.

## Guards inside the kusi module (no core touch)

- `KusiWidget` and `LockWidget` are exported `APPWIDGET_UPDATE` receivers. They render only into their own placed
  ids (`KusiWidgets.ownIds`), never into a stock widget id an update broadcast may carry.
- Renders run whole and in start order (`SerialRenderer`: a fair `Mutex`, as the stock `WidgetUpdaterImpl`'s
  `renderMutex`), so an older render that waits on the database can never put the previous BG back on a widget.
- `WidgetBolusActivity` (quick bolus, switched off) cancels its own open protection prompts in `onDestroy`
  (`OwnProtectionRequests`), so they never show up later in the main activity.

## What the 4.x stock widget keeps

`app.aaps.ui.widget.Widget` (the stock Glance widget) is untouched. In 3.4 the kusi glass widget *was*
`app.aaps.ui.widget.Widget`, so a placed 3.4 home widget turns into the stock 4.x widget after the update; the
kusi widget is placed again as "AAPS kusi".

## Before `QUICK_BOLUS_ENABLED` is switched on

Only after a supervised test on the phone: the PIN, password and biometric prompts in the translucent
`WidgetBolusActivity`; the master's confirmation lines and the `closeAt` auto-close; cancel, home and screen off
discarding the prepared bolus (SMB pause released) and cancelling an open prompt; commit, then IOB and the treatment
entry; the `BOLUS_ERROR` alarm on a failed delivery. One stock `ProtectionCheck` behaviour stays: it holds one
pending prompt per kind, so a widget prompt cancels a prompt the main activity had open at that moment (the main
activity then shows its "authorization failed" dialog). No bolus can follow from that.
