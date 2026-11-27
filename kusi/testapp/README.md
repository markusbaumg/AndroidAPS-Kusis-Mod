# AAPS 4 Test (kusi test app)

A second app, **"AAPS 4 Test"** (`info.nightscout.androidaps.kusi4test`), built from this 4.x tree, that runs next to
the real AAPS on the loop phone. It has the **virtual pump only**. It gets the same 1-minute Libre readings from
Juggluco, so AutoISF 4.x can be watched on real data before the real app is updated. It cannot reach the pod.

Nothing in the real build changes. The test build is the `full` flavor of `:app`, changed by the Gradle init script
`kusi4test.init.gradle`; this module (`:kusi:testapp`) is only in the build when that script is passed.

```
make build-test GRADLEW=../gradle-locked.sh     # in a worktree under ~/dev/autoisf4-wt
make verify-test                                 # package, cert, version, forbidden parts (runs after build-test too)
make install-test DEVICE=<serial>                # another phone; the loop phone needs LOOP_PHONE=yes
```

Tests (always with the init script):

```
gradle-locked.sh -I kusi/testapp/kusi4test.init.gradle :kusi:testapp:testDebugUnitTest
gradle-locked.sh -I kusi/testapp/kusi4test.init.gradle :app:testFullDebugUnitTest --tests 'app.aaps.kusi.testapp.*'
```

Only the filtered app test: in the test build `PumpDriverBucketTest` (testFull) fails on purpose, there are no drivers.

## What the init script changes (full variants of :app only)

| Item | Real AAPS | AAPS 4 Test |
|---|---|---|
| applicationId | `info.nightscout.androidaps` | `info.nightscout.androidaps.kusi4test` |
| Name, icon | AAPS, stock icon | "AAPS 4 Test", orange icon (`@mipmap/ic_kusi4test`) |
| versionName | `4.0.0-aisf3.2.1` | `4.0.0-aisf3.2.1-kusi4test` |
| Pump drivers | all `:pump:*` | none, only `:pump:virtual` (dex checked by `verify-test`) |
| Log folder | `Documents/aapsLogs` | `Documents/aapsLogs_kusi4test` (generated `logback.xml`) |
| Firebase | real project | dummy project `kusi4test-offline`, collection off from the first start |
| Build output | `app/build/outputs/...` | `app/build/kusi4test/outputs/...`, copied to `build/kusi4test-dist/` |
| Signing | owner key | owner key (same cert `6ff302f5…cd4b166b`) |

## Collisions with the installed app, and what was done

| What | Shared name? | Done |
|---|---|---|
| Database, settings, internal files, notification channels, job/alarm ids | no, per package | nothing to do |
| FileProvider `${applicationId}.fileprovider`, androidx-startup, Firebase init provider | no, derived from the id | nothing to do |
| Log folder `/storage/emulated/0/Documents/aapsLogs` (logback.xml, also log export and Autotune) | **yes** | own folder `aapsLogs_kusi4test` |
| Settings export folder (the "AAPS directory", picked with the system folder dialog) | only if the same folder is picked | pick `Documents/AAPS4Test`; see "Settings" below |
| `Documents/AAPS/results` (APS result dumps, engineering mode only) | yes, fixed path | not changed; only written in engineering mode |
| Permission `app.aaps.weardata.permission` (signature, fixed name, the real app defines it too) | **yes** | removed with its receiver |
| `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | no, derived | nothing to do |
| Deep links `androidaps://setup-openhumans`, `aaps://…/tidepool` | **yes** (a chooser would appear) | activities removed |
| SMS receiver, SMS permissions | – | removed |
| Bluetooth permissions | – | removed: Android refuses any pod connection |
| Wear Data Layer (`DataLayerListenerServiceMobile`, capability `androidaps_mobile`) | no: the Data Layer only joins apps with the same package and cert | service removed and WearPlugin off anyway; the watch keeps talking to the real app only |
| Garmin (`IQGarminBindingService`, local HTTP server on a fixed port) | **yes**, the port | service removed, GarminPlugin off |
| Broadcasts sent: xDrip (`NEW_SGV`…, `NewCalibration`), Tizen `info.nightscout.androidaps.status` | **yes**, the same actions | XdripPlugin and TizenPlugin off |
| Broadcasts received: `DataReceiver` (BgEstimate and the other CGM actions) | the actions, by design | kept: this is how BG comes in. Juggluco sends explicitly per package |
| Widgets | labels | kusi widgets "TEST AAPS 4 kusi", "TEST AAPS 4 lock screen" (de-DE: "TEST AAPS 4 Sperrbildschirm"); stock widgets carry the app name |
| Widget bolus and wizard dialogs: `taskAffinity app.aaps.widgetbolus / widgetwizard` | **yes** (tasks are found by affinity across apps) | own affinities `info.nightscout.androidaps.kusi4test.widget*` |
| Account types, shortcuts, Health Connect | none in either app | nothing to do |

## Interlocks compiled into the test build

| Interlock | Where | Proof |
|---|---|---|
| Only the virtual pump: the driver modules are not in the APK; a start with any other pump plugin fails | init script, `KusiTestInterlock.checkPumps` | `KusiTestAppGraphTest`, `KusiTestInterlockTest` (`a real pump driver in the build stops the start`), `make verify-test` (dex) |
| No Bluetooth | overlay manifest | `make verify-test` |
| Nightscout, SMS, Tidepool, Open Humans, xDrip/Tizen broadcasts, Garmin, Wear forced off and hidden; their stored switches written off before ConfigBuilder starts plugins, at start and after an import | `KusiTestInterlock` via `KusiTestConfigBuilder` | `KusiTestInterlockTest`, `KusiTestDecoratorsTest`, `KusiTestAppGraphTest` (names exist in the graph) |
| NS upload off, client control off, SMS numbers and remote commands cleared, Firebase off, cloud settings export off: written at every start | `KusiTestInterlock`, `KusiTestEarlyInit` | `KusiTestInterlockTest` |
| Settings import drops pump selection, pod state and pump driver keys, NS URL/secret/token, SMS numbers, Tidepool/Open Humans logins, NS pairing, the forbidden plugins' switches; writes upload and client control off | `KusiTestImportExportPrefs`, `KusiTestRules.filterImport` | `KusiTestRulesTest`, `KusiTestDecoratorsTest` |
| Banner: ongoing notification "TEST - virtual pump" (orange, own channel), posted again on every BG value | `KusiTestBanner` | needs a device |

Client control ("hardened mode") is written off, but simple mode turns it on again by design; with Nightscout off it
has no channel. SMS is off three times: plugin forced off (so its number list is never filled), numbers cleared, no
SMS permission.

## BG input: Juggluco

How the readings reach AAPS today (Juggluco source, HEAD 81f59687, 2026-11-15, and the installed 3.4 kusi build):
Juggluco's "xDrip broadcast" (`SendLikexDrip`) sends `com.eveningoutpost.dexdrip.BgEstimate` with glucose, slope,
time and `SourceInfo` "Libre3". It builds one Intent and sends it once for every package in its receiver list
(`setPackage(name)`, explicit, `FLAG_INCLUDE_STOPPED_PACKAGES`), at most one value per 55 s. AAPS receives it in
`DataReceiver` and the xDrip BG source plugin (3.4 and 4.x the same).

What the owner changes in Juggluco, after the test app is installed:

1. Juggluco → Settings → tap **xDrip broadcast**. A list of all apps that listen to BgEstimate appears.
2. `info.nightscout.androidaps` is ticked. Also tick **`info.nightscout.androidaps.kusi4test`**. Leave the rest.
3. Press **Save**.
4. In the test app select "xDrip+" as BG source (setup wizard or Config Builder).
5. Check the real AAPS: a new value within 2 minutes, loop runs.

Could it disturb the real feed? The real app's broadcast is unchanged: same intent, same extras, same timing, its own
`sendBroadcast` call; the second package only adds one more call. The risk is a slip in the dialog: unticking the real
app and saving stops the real loop's BG (it then stops looping on no BG). Cancel and back keep the list (they only clear
it when none of the saved apps listens any more). Juggluco rewrites the list by itself only on an old settings
migration (`initVersion < 13`), not in normal use. Before uninstalling the test app, untick it (harmless if forgotten:
a broadcast to a missing package goes nowhere).

A kusi relay is not needed: Juggluco sends to several apps itself. A relay through the real app would mean changing the
3.4 app or turning on its xDrip broadcasts, which also reach xDrip and others. Not recommended.

## Settings

Import the latest 3.4 export into the test app (Maintenance → Import, pick the real app's export folder). The filter
drops the pod state and pump selection and the secrets, so the test app comes up with the virtual pump. Then set the
test app's AAPS directory to its own folder (`Documents/AAPS4Test`), so its exports are never offered to the real app's
import.

## Emulator rehearsal: in-place update 3.4 → 4.x and rollback (commands only)

Needs the emulator and an image (about 4 GB). Nothing below was run.

```
SDK=/opt/homebrew/share/android-commandlinetools
$SDK/cmdline-tools/latest/bin/sdkmanager "emulator" "platform-tools" "platforms;android-35" \
    "system-images;android-35;google_apis;arm64-v8a"
$SDK/cmdline-tools/latest/bin/avdmanager create avd -n aaps-rehearsal -k "system-images;android-35;google_apis;arm64-v8a" -d pixel_8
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
#    import the last 3.4 export, check loop; on the phone a new pod is needed (the pairing is gone)

# 4. the test app next to it (this build)
adb -s emulator-5554 install build/kusi4test-dist/aaps4test-full-release.apk
adb -s emulator-5554 shell pm list packages | grep nightscout     # both packages
```

The watch half of the pair is not rehearsed here (it needs a paired Wear OS emulator). On the emulator the BG comes
from the virtual "Random BG" source, not Juggluco.

## Not done here / needs a device

- Owner decisions: Nightscout read-only "shadow" mode (needs NSClient back and a read-only token), whether to enforce a
  separate settings folder in code, keep or drop imported automations, signing key for the test app.
- Device tests: the banner and icon, Firebase start with the dummy project, Juggluco sending to both apps, the log
  folder, a settings import of the real 3.4 export, that the permissions sheet does not nag about Bluetooth.
