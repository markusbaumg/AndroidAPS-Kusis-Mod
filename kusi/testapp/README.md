# AAPS 4 Test (kusi test app)

A second app, **"AAPS 4 Test"** (`info.nightscout.androidaps.kusi4test`), built from this 4.x tree, that runs next to
the real AAPS on the loop phone. It has the **virtual pump only**. It gets the same 1-minute Libre readings from
Juggluco, so AutoISF 4.x can be watched on real data before the real app is updated. It cannot reach the pod.

Nothing in the real build changes. The test build is the `full` flavor of `:app`, changed by the Gradle init script
`kusi4test.init.gradle`; this module (`:kusi:testapp`) is only in the build when that script is passed.

```
make build-test GRADLEW=../gradle-locked.sh     # in a worktree under ~/dev/autoisf4-wt
make verify-test                                 # package, cert, version, log folder, forbidden parts (runs after build-test too)
make install-test DEVICE=<serial>                # a phone without the real AAPS; the loop phone needs LOOP_PHONE=yes
```

Tests (always with the init script):

```
gradle-locked.sh -I kusi/testapp/kusi4test.init.gradle :kusi:testapp:testDebugUnitTest
gradle-locked.sh -I kusi/version-code.init.gradle -PkusiVersionCode=1600 -I kusi/testapp/kusi4test.init.gradle :app:testFullDebugUnitTest
```

In the test build the init script leaves six `:app` test classes out, because they check the pump driver wiring of
the real build and cannot pass without the drivers: `PumpDriverBucketTest`, `PumpViewModelsTest`,
`PumpEntryPointInjectorsTest`, `GraphScopeStabilityTest` (the empty driver map shows up as a new accessor),
`PluginLifetimeWorkScanTest` (waivers for driver classes not on the classpath) and `PreferenceKeySnapshotTest`. The
last one would also **rewrite the tracked `app/src/testFull/resources/prefs-schema.txt`** without the 173 driver keys
and ask for it to be committed. Never commit a snapshot or other test output from a `-I kusi4test` run. The real
build (without the init script) runs all of them.

## What the init script changes (full variants of :app only)

| Item | Real AAPS | AAPS 4 Test |
|---|---|---|
| applicationId | `info.nightscout.androidaps` | `info.nightscout.androidaps.kusi4test` |
| Name, icon | AAPS, stock icon | "AAPS 4 Test", orange icon (`@mipmap/ic_kusi4test`) |
| versionName | `4.0.0-aisf3.2.1` | `4.0.0-aisf3.2.1-kusi4test` |
| Pump drivers | all `:pump:*` | none, only `:pump:virtual` (dex checked by `verify-test`) |
| Widgets | stock and kusi widgets | **none** (overlay manifest removes every widget and the widget bolus/wizard dialogs) |
| Log folder | `Documents/aapsLogs` | `Documents/aapsLogs_kusi4test` (generated `logback.xml`, checked by `verify-test`) |
| Firebase | real project | dummy project `kusi4test-offline`, collection off from the first start |
| Build output | `app/build/outputs/...` | `app/build/kusi4test/outputs/...`, copied to `build/kusi4test-dist/` |
| Signing | owner key | owner key (same cert `6ff302f5…cd4b166b`) |

## Collisions with the installed app, and what was done

| What | Shared name? | Done |
|---|---|---|
| Database, settings, internal files, notification channels, job/alarm ids | no, per package | nothing to do |
| FileProvider `${applicationId}.fileprovider`, androidx-startup, Firebase init provider | no, derived from the id | nothing to do |
| Log folder `/storage/emulated/0/Documents/aapsLogs` (logback.xml, also log export, Autotune and the daily log clean-up) | **yes** | own folder `aapsLogs_kusi4test` |
| AAPS directory (settings exports `preferences/`, CSV and watch faces `exports/`, `temp/`, `extra/`), picked with the system folder dialog | **yes**, if the same folder is picked | **in code**: the test app writes only into a folder with "test" in its name (`KusiTestFileListProvider`), and its settings exports end in `_kusi4test.json`. See "Settings" |
| `Documents/AAPS/results` (APS result dumps, engineering mode only) | yes, fixed path | redirected to `Documents/AAPS_kusi4test/results` |
| Google Drive folders (settings, logs, user entries) of the owner's account | **yes** | no cloud: sign-in and setup refused (`KusiTestCloudDirectoryManager`), storage type forced "local", every cloud switch forced off before each export (`KusiTestImportExportPrefs`) |
| Permission `app.aaps.weardata.permission` (signature, fixed name, the real app defines it too) | **yes** | removed with its receiver |
| `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | no, derived | nothing to do |
| Deep links `androidaps://setup-openhumans`, `aaps://…/tidepool` | **yes** (a chooser would appear) | activities removed |
| SMS receiver, SMS permissions | – | removed |
| Bluetooth permissions | – | removed: Android refuses any pod connection |
| Wear Data Layer (`DataLayerListenerServiceMobile`, capability `androidaps_mobile`) | no: the Data Layer only joins apps with the same package and cert | service removed and WearPlugin off anyway; the watch keeps talking to the real app only |
| Garmin (`IQGarminBindingService`, local HTTP server on a fixed port) | **yes**, the port | service removed, GarminPlugin off |
| Broadcasts sent: xDrip (`NEW_SGV`…, `NewCalibration`), Tizen `info.nightscout.androidaps.status` | **yes**, the same actions | XdripPlugin and TizenPlugin off, switching them on refused |
| Broadcasts received: `DataReceiver` (BgEstimate and the other CGM actions) | the actions, by design | kept: this is how BG comes in. Juggluco sends explicitly per package |
| Widgets (kusi widget with two bolus buttons, lock screen widget, stock BG/IOB widgets) and their dialogs (fixed task affinities `app.aaps.widgetbolus` / `widgetwizard`) | **yes**: a placed test widget looks exactly like the real one | **all removed** from the test app. A bolus on a test widget is only virtual, and its IOB and SMB history are the virtual pump's |
| Account types, shortcuts, Health Connect | none in either app | nothing to do |

## Interlocks compiled into the test build

| Interlock | Where | Proof |
|---|---|---|
| Only the virtual pump: the driver modules are not in the APK; a start with any other pump plugin fails | init script, `KusiTestInterlock.checkPumps` | `KusiTestAppGraphTest`, `KusiTestInterlockTest`, `make verify-test` (no class under `app/aaps/pump/` but `virtual/`, none under `info/nightscout/`) |
| No Bluetooth | overlay manifest | `make verify-test` |
| Nightscout, SMS, Tidepool, Open Humans, xDrip/Tizen broadcasts, Garmin, Wear forced off and hidden; their stored switches written off before ConfigBuilder starts plugins, at start and after an import | `KusiTestInterlock` via `KusiTestConfigBuilder` | `KusiTestInterlockTest`, `KusiTestEffectiveValuesTest`, `KusiTestDecoratorsTest`, `KusiTestAppGraphTest` (names exist in the graph) |
| Switching one of them on, or any pump but the virtual one, is refused (setup wizard, Config Builder, client-control QR scan, automations). Needed because the enforcement only makes a plugin *report* itself off; `setPluginEnabled(true)` would still run its `onStart` | `KusiTestConfigBuilder` | `KusiTestDecoratorsTest`, `KusiTestInterlockTest` (`the enforcement alone does not stop onStart…`) |
| NS upload off, client control off, SMS numbers and remote commands cleared, Firebase off, every cloud export off, cloud storage type "local": written at every start | `KusiTestInterlock`, `KusiTestEarlyInit` | `KusiTestInterlockTest`, `KusiTestEffectiveValuesTest` |
| Settings import drops pump selection, pod state and pump driver keys, NS URL/secret/token, SMS numbers, Tidepool/Open Humans/Google Drive logins, NS pairing, the real app's AAPS directory, the forbidden plugins' switches; writes upload, client control and the cloud off; sets the virtual pump type to "Omnipod Dash" when the export selects the Dash | `KusiTestImportExportPrefs`, `KusiTestRules.filterImport` | `KusiTestRulesTest`, `KusiTestDecoratorsTest` |
| Writes only into a test folder (settings/CSV/watch face exports, temp, extra); exports named `*_kusi4test.json` | `KusiTestFileListProvider` | `KusiTestFileListProviderTest`, `KusiTestRulesTest` |
| No cloud, through the stock export code (manual, unattended/automation, CSV) | `KusiTestImportExportPrefs`, `KusiTestCloudDirectoryManager` | `KusiTestNoCloudTest` (real `ImportExportPrefsImpl` over a real `PreferencesImpl`, with controls showing the stock code does upload in the same state) |
| No widgets | overlay manifest | `make verify-test` |
| Banner: ongoing notification "TEST - virtual pump" (orange, own channel), posted again on every BG value | `KusiTestBanner` | needs a device |

**Simple mode** (the default of a fresh install, unless the import says otherwise): `Preferences.get` answers the
defaults of keys "defaulted by simple mode", whatever is stored. Client control (`ns_allow_client_control`, hardened
mode) then reads **on**, and Nightscout upload (`ns_upload`) with it, although the interlock stores both off. This is
pinned by `KusiTestEffectiveValuesTest`. It opens no way out: NSClientV3 is never started (stored switch off,
switching on refused) and has no URL or token (stripped on import), and nothing else uploads. Firebase reads the raw
store, so its stored off holds in simple mode too. The test app does not force simple mode off, because the shadow
run should use the same settings as the real loop.

## BG input: Juggluco

How the readings reach AAPS today (Juggluco source, HEAD 81f59687, 2026-11-15, and the installed 3.4 kusi build):
Juggluco's "xDrip broadcast" (`SendLikexDrip.broadcastglucose`) sends `com.eveningoutpost.dexdrip.BgEstimate` with
glucose, slope, time and `SourceInfo` "Libre3". It builds one Intent and sends it once for every package in its
receiver list (`setPackage(name)`, explicit, `FLAG_INCLUDE_STOPPED_PACKAGES`). The Java sender itself has no rate
limit and no cap. The limits are elsewhere: its caller `SuperGattCallback` sends at most once per 55 s
(`mininterval=55`, the same gate as the LibreLink and EverSense broadcasts), and the list is stored natively as
`BroadcastListeners<10> xdripBroadcast` (`settings.hpp`; `setxdripRecepters` keeps at most 10 names). AAPS receives it
in `DataReceiver` and the xDrip BG source plugin (3.4 and 4.x the same).

What the owner changes in Juggluco, after the test app is installed:

1. Juggluco → Settings → tap **xDrip broadcast**. A list of all apps that listen to BgEstimate appears.
2. `info.nightscout.androidaps` is ticked. Also tick **`info.nightscout.androidaps.kusi4test`**. Leave the rest.
3. Press **Save**.
4. In the test app select "xDrip+" as BG source (setup wizard or Config Builder).
5. Check the real AAPS: a new value within 2 minutes, loop runs.

Could it disturb the real feed? The real app's broadcast is unchanged: same intent, same extras, same timing, its own
`sendBroadcast` call; the second package only adds one more call. The list holds up to 10 receivers, so two do not
push anything out. The risk is a slip in the dialog: unticking the real app and saving stops the real loop's BG (it
then stops looping on no BG). Cancel and back keep the list (they only clear it when none of the saved apps listens
any more). Juggluco rewrites the list by itself only on an old settings migration (`initVersion < 13`), not in normal
use. Before uninstalling the test app, untick it (harmless if forgotten: a broadcast to a missing package goes nowhere).

A kusi relay is not needed: Juggluco sends to several apps itself. A relay through the real app would mean changing the
3.4 app or turning on its xDrip broadcasts, which also reach xDrip and others. Not recommended.

## Settings

The test app writes only into a folder with "test" in its name. In any other folder (the real app's `Documents/AAPS`
too) it refuses every write: exports show "AAPS 4 Test writes only into a folder with "test" in its name…", log export
and the daily clean-up of `temp/` do nothing there, and `extra/` (engineering mode, password reset markers) is not
looked at. It may still **read** the settings exports of any folder, for an import.

1. In the system folder dialog of the test app (Maintenance → AAPS directory) create and pick `Documents/AAPS4Test`.
2. Copy the latest 3.4 export from `Documents/AAPS/preferences/` to `Documents/AAPS4Test/preferences/` with the Files
   app. (Alternative: point the test app at `Documents/AAPS` only for the import; reading is allowed, writing is
   refused. If that folder has no `preferences/` subfolder, the stock listing creates an empty one; no file is written.
   Then switch back to `Documents/AAPS4Test`.)
3. Maintenance → Import. The filter drops the pod state, pump selection, secrets and the real app's folder, so the test
   app comes up with the virtual pump.
4. Check Config Builder → Virtual pump → type: **Omnipod Dash**. The import sets it when the export selects the Dash
   driver; otherwise the virtual pump stays "Generic AAPS", whose bolus and TBR steps differ from the pod, and the SMB
   sizes and TBRs of the shadow run would not match the real loop.

The test app's exports are named `<date>_full_kusi4test.json`, so if one is ever copied to the real app's folder its
import list shows it as a test file. Never import a `_kusi4test` file into the real app: it selects the virtual pump.

## Emulator rehearsal: in-place update 3.4 → 4.x and rollback (commands only)

The loop phone runs Android 16 (API 36), so the rehearsal uses an API 36 image; API 35 is listed as a second run
(the package manager's downgrade handling and the `Documents/aapsLogs` storage access are the parts that can differ
between versions). Needs the emulator and an image (about 4 GB each). Nothing below was run.

```
SDK=/opt/homebrew/share/android-commandlinetools
$SDK/cmdline-tools/latest/bin/sdkmanager "emulator" "platform-tools" "platforms;android-36" \
    "system-images;android-36;google_apis;arm64-v8a"
#   second run on the previous version: "platforms;android-35" "system-images;android-35;google_apis;arm64-v8a"
$SDK/cmdline-tools/latest/bin/avdmanager create avd -n aaps-rehearsal -k "system-images;android-36;google_apis;arm64-v8a" -d pixel_8
$SDK/emulator/emulator -avd aaps-rehearsal -no-snapshot-save &
adb -s emulator-5554 wait-for-device

# 1. the installed pair today: 3.4.2.6 kusi phone app (from ~/dev/autoisf: make build -> dist/)
adb -s emulator-5554 install ~/dev/autoisf/dist/app-full-release.apk
#    set up with the virtual pump, closed loop, import a 3.4 export without the pod; let it loop on random BG for an hour
adb -s emulator-5554 shell dumpsys package info.nightscout.androidaps | grep -E 'versionCode|versionName|signatures'

# 2. in-place update to 4.x (from ~/dev/autoisf4: make build VERSION_CODE=1600 -> dist/)
adb -s emulator-5554 install -r ~/dev/autoisf4/dist/app-full-release.apk
#    expect: same settings, DB migrated 32 -> 36, loop runs, IOB not 0
adb -s emulator-5554 shell run-as info.nightscout.androidaps ls databases   # works only on a debuggable build; else check in the app

# 3. rollback: a 3.4 APK cannot go over 4.x (lower version code, newer DB)
adb -s emulator-5554 install -r ~/dev/autoisf/dist/app-full-release.apk     # expect INSTALL_FAILED_VERSION_DOWNGRADE
#    (never force it with -d: the 3.4 app cannot open the migrated 4.x database)
#    the real rollback, as in PLAN_AAPS4: export settings in 4.x, open loop, then
adb -s emulator-5554 uninstall info.nightscout.androidaps
adb -s emulator-5554 install ~/dev/autoisf/dist/app-full-release.apk
#    import the last 3.4 export (never a *_kusi4test.json), check loop; on the phone a new pod is needed (the pairing is gone)

# 4. the test app next to it (this build); the emulator has the real AAPS, so the guard wants LOOP_PHONE=yes
#    (an image that reports no ro.serialno is refused: the guard fails closed)
make install-test DEVICE=emulator-5554 LOOP_PHONE=yes
adb -s emulator-5554 shell pm list packages | grep nightscout     # both packages
```

The watch half of the pair is not rehearsed here (it needs a paired Wear OS emulator). On the emulator the BG comes
from the virtual "Random BG" source, not Juggluco.

## Not done here / needs a device

- Owner decisions: Nightscout read-only "shadow" mode (needs NSClient back and a read-only token), keep or drop
  imported automations, signing key for the test app, whether simple mode should be forced off in the test app.
- Device tests: the banner and icon, no widget in the widget picker, Firebase start with the dummy project, Juggluco
  sending to both apps, the log folder, a settings import of the real 3.4 export (virtual pump type Dash), the export
  refusal in `Documents/AAPS` and an export in `Documents/AAPS4Test`, that the permissions sheet does not nag about
  Bluetooth, and that the Google Drive sign-in fails cleanly.
