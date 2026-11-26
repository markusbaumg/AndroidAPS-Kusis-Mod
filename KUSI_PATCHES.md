# KUSI patches: track phone-widgets

Every touch of a core (non-kusi) file in branch `kusi/4.0.0-phone-widgets`. The kusi phone widgets live in
the new module `:kusi:widgets` (`kusi/widgets`, packages `app.aaps.kusi.widget*`). Core files only get the
hooks below, each marked `// KUSI: <topic>`.

Ported from the kusi 3.4.2.6 build (AAPS 3.4.2.6 + AutoISF 3.2.1). Nothing here changes dosing math,
SMB/AutoISF logic, limits or loop timing. The quick bolus is compiled in but switched off
(`KusiWidgets.QUICK_BOLUS_ENABLED = false`).

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `settings.gradle` | `include ':kusi:widgets'` | build include, `// KUSI: phone widgets` | new module for the kusi home widget, the lock-screen widget, the quick-bolus confirmation and the wizard entry | `:kusi:widgets:testDebugUnitTest`, compile of `:app` |
| `app/build.gradle.kts` | `implementation(project(":kusi:widgets"))` | one dependency line, `// KUSI: phone widgets` | puts the module (classes, manifest entries, Metro contributions) into the app | `:app` `KusiWidgetsGraphTest` |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `@Inject lateinit var kusiWidgetWizard` | one DI field, `// KUSI: widget wizard` | the main activity reaches the armed calculator-pill request | `:app` `KusiWidgetsGraphTest` (hooks present), compile of `:app` |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `onCreate`: `kusiWidgetWizard.attach(this, savedInstanceState)` | one call, `// KUSI: widget wizard` | sees the first intent and every `onNewIntent` (listener), so only an armed `OPEN_WIZARD` intent from `WidgetWizardActivity` opens the wizard | `KusiWidgetsGraphTest` (hooks present) |
| `app/src/main/kotlin/app/aaps/ComposeMainActivity.kt` | `refreshOnResume`: `else kusiWidgetWizard.openIfRequested(this) { ... }` | one call in the `GRANTED` branch of the APPLICATION protection, `// KUSI: widget wizard` | after the app protection is granted, opens the bolus wizard once per armed tap through the stock `NavigationRequest.Element(ElementType.BOLUS_WIZARD)`, which asks the BOLUS authorization like the overview button; retries up to 3 s while `navController` is not built yet (cold start) | `KusiWidgetPortTest` (`retryUntil`), `KusiWidgetsGraphTest` (hooks present) |

## Not a file edit, but a core behaviour change through DI

| file | symbol | kind | why | guarding test |
|---|---|---|---|---|
| `kusi/widgets/.../KusiWidgetUpdater.kt` | `@ContributesBinding(AppScope::class, replaces = [WidgetUpdaterImpl::class])` | Metro binding replacement | every `WidgetUpdater.update(from)` (MainApp minute tick and language change, `PostCalculationRunner`, stock `WidgetConfigureActivity`) first calls the stock `WidgetUpdaterImpl.update(from)` unchanged, then fans out to the kusi widgets on its own single thread (never on the loop workflow's thread, never throws into the caller) | compile of `:app` (Metro fails on a duplicate `WidgetUpdater` binding) |
| `kusi/widgets/.../app/aaps/ui/widget/LockWidget.kt` | class `app.aaps.ui.widget.LockWidget` | kusi class in a core package name | the launcher and Good Lock LockStar store a placed widget by its component name: the 3.4 name keeps a placed lock-screen widget across the in-place update. No such class exists in 4.x `:ui` | `KusiWidgetPortTest` (component name), `KusiWidgetsGraphTest` (injector) |

## Resources and manifest

All kusi resources are new files in `kusi/widgets/src/main/res`, prefixed `kusi_` (3.4's `widget_layout` would
have silently overridden the stock 4.x `ui` layout of the same name in the resource merge). The receivers and
activities are declared in `kusi/widgets/src/main/AndroidManifest.xml`; the manifests of `:app` and `:ui` are not
edited. `WidgetBolusActivity` and `WidgetWizardActivity` are not exported and have no intent filter.

## What the 4.x stock widget keeps

`app.aaps.ui.widget.Widget` (the stock Glance widget) is untouched. In 3.4 the kusi glass widget *was*
`app.aaps.ui.widget.Widget`, so a placed 3.4 home widget turns into the stock 4.x widget after the update; the
kusi widget is placed again as "AAPS kusi".
