# Switch to AAPS 4 + AutoISF 3.2.1 (kusi): checklist for Saturday 28 Nov 2026

Build: worktree `/Users/markus/dev/autoisf4-wt/int-r7`, branch `integration/kusi-4.0.0-r7`, commit `2d30cc1ece`,
version code 1600, version name `4.0.0-aisf3.2.1` (app shows "4.0.0-aisf3.2.1 (2d30)", log `BuildVersion: 2d30cc1-2026.11.28`).
APKs (also copied to `/Users/markus/dev/autoisf4-wt/release-candidates/r7-2d30cc1/`, `SHA256SUMS` there):
- phone `dist/app-full-release.apk` sha256 `4c66ddb3cb96a335e8d0227421e9472f8238d497864f037ccb7b9d7054e27d7b`
- watch `dist/wear-full-release.apk` sha256 `bd765e86fcc25b14fa5152d595ba898208e32685468b0ea3dcea04e9e9e0925c`
- test app `build/kusi4test-dist/aaps4test-full-release.apk` sha256 `7b15c2134073c1419f576947cf6c80e9013233686c2967f4403554ea5a7ef55d`
- cert of all three `6ff302f5…cd4b166b` (make verify / verify-test OK, 28 Nov 02:45).
Contents on top of r3: widget redesign fixes and TEST widgets (r5/r6), settings carry-over (graphs, quick-launch toolbar,
widget tint), widget language follows the phone, widget and watch clipping fixes, watch German texts. No dosing change.
Tests on 2d30cc1ece: kusi/widgets 204, wear 871, implementation 1509, app 210, plugins/sync 1297, core/keys 39, 0 failures.
Rehearsed 28 Nov 02:46 on emulator-5580 with the real 3.4 data copy: ready after 27 s, 0 crashes, all log lines of step 7.
Fallback build if r7 is ever in doubt: `release-candidates/r6-3f027ac/` (tested, without tonight's fixes).
Installed today: 3.4.2.6+aisf3.2.1, commit `f8722fff3a`, version code 1500.
Nothing in this list is done without the owner's go at that step.

## When

Saturday MORNING 28 Nov (owner moved it from the afternoon), with the current pod still running (owner decision 27 Nov:
keep the old pod if it survives).
The pod reaches 72 h at 18:40 (alerts Sunday 00:40 and 01:40, hard stop 02:40), so the update should be done well
before 18:40. At home on Wi-Fi, phone charged, BG stable, no bolus in the last hours if possible, three quiet hours
afterwards. Pen and a spare pod at hand.

## Before the day (owner)

- [ ] Free at least 5 GB on the phone (it is 96 % full; the first start rewrites a 531 MB database).
- [ ] Reliable USB cable for the phone. Watch: wireless debugging on, `adb devices` shows phone and watch.
- [ ] Watch charged.

## Go conditions (Claude checks, each must be true)

- [ ] Test app looped overnight on real readings; its decisions compared with the real loop, differences explained.
- [ ] All tests of touched modules pass on the final commit; only the port's own 2 display tests fail.
- [ ] `make verify`: both APKs carry cert `6ff302f5…cd4b166b`, package `info.nightscout.androidaps`, code 1600.
- [ ] The APK pair is built from the commit that was tested; commit and APK hashes written down.
- [ ] Free space on the phone at least 2 x database size plus 2 GB.

## Step by step

1. **Loop off in 3.4.** Set the loop to disabled. Cancel a running temp basal. No bolus running.
   The app starts itself right after the install, so this must be done before it.
2. **Notes.** Screenshot of the 3.4 overview: IOB, COB, temp basal, last bolus, profile, target.
3. **Fresh export** in 3.4 (Maintenance, export). Claude copies it to the Mac. This file is the rollback.
4. **The pod stays on.** Do NOT deactivate it. With the loop disabled and no temp basal running it delivers the
   profile basal on its own during the update.
5. **Install phone** from `/Users/markus/dev/autoisf4-wt/int-r7`: first `shasum -a 256 dist/*.apk` must match the hashes
   above, then `make install-phone DEVICE=<loop phone serial from ~/.config/kusi/devices.mk> LOOP_PHONE=yes`. Charger on, screen on, do not close the app.
   First start takes 10 s to 2 min ("Optimizing database"; rehearsal: 27 s).
6. **Install watch** right away: `make install-watch DEVICE=<watch ip:port> LOOP_PHONE=yes`. Until then the wrist shows no data.
7. **Check the conversion** (Claude reads the log, owner looks at the screen). All must hold:
   - log: `BuildVersion: 2d30cc1-2026.11.28`
   - log: `Moved 636 settings … read back the same` (number may differ slightly, both numbers equal)
   - log: `KUSI: migrated 'maintenance_cleanup_days' = 14 to 'kusi_history_keep_days' = 16`
   - log: `KUSI: migrated 'graphconfig' of 3.4 to 'compose_graphconfig'` (main screen: BG, IOB / BAS, then the four ISF graphs)
   - log: `KUSI: quick-launch: 3.4 overview buttons carried over` (toolbar: Insulin, Carbs, Calculator, gear)
   - log: `Insulin migration: 45 min peak, 6.0 h DIA, from RECORD`
   - log: `Migration to DB 33 complete`
   - no `Fatal initialization error`
   - If a notification says "Access to the AAPS directory was lost": tap Select and choose the same AAPS folder again
     (seen on the emulator, where the folder grant does not exist; on the phone the in-place update should keep it).
   - profile "<your profile>" active, target 5.0, units mmol/L
   - IOB close to the note from step 2 (lower by normal decay)
   - APS = AutoISF, smoothing = UKF, glucose source = xDrip, readings arriving every minute
   - loop still disabled
8. **Settings check** (preferences): simple mode off; max IOB 7.0; SMB minutes 240 (both); SMB delivery ratio 0.2;
   loop interval 1; SMB interval 1; iobTH 80 %; history days 16; activity monitor step source = phone.
   Also: Manage > Authorized clients must show NO client and remote control (hardened mode) OFF. On a fresh
   install simple mode switches it on by default; after the in-place update it must be off, because simple mode is off.
   Also: phone alarm volume up (4.x plays AAPS alarms on the ALARM stream, setting "Override Do Not Disturb" on), and
   look at the bolus wizard once before the first meal bolus (always a % slider plus a separate correction field in U).
9. **Permissions**: notifications as wanted, battery optimisation off for AAPS, exact alarms, nearby devices (Bluetooth).
10. **First contact with the old pod** (first real pump contact of this build, watch it):
    - Dash tab: refresh the pod status. It must show the same pod (reservoir, time active) without an error.
    - Set a temp basal by hand for 30 min and cancel it. Both must be confirmed by the pod.
    - If both work: the pod survived. Keep it until its normal end and change it in version 4 as usual.
    - If version 4 cannot talk to the pod (no status, errors, "no active pod"): do not retry for long. Remove the pod,
      discard the pod in the app if it still shows one, and activate a new pod in version 4.
11. **Watch**: select Halo, check BG, loop age, IOB. One test bolus request from the wrist, cancelled on the confirm screen
    (do NOT press the green check): the last line stops above the page dots. Numbers on the watch keep the dot ("7.1"),
    as with 3.4. When switching to Glass, the card should appear right away.
12. **Close the loop.** Watch the first runs: a run on every reading, temp basal accepted by the pod, SMB delivered and recorded.
13. **Widgets**:
    - Lock screen (Good Lock LockStar, widget id 15): it keeps its place (same component). Within about a minute it shows
      values again, in German ("jetzt · IOB …"); the "j" is whole and nothing is cut.
    - Home screen: the old widget (id 6) becomes the stock 4.x widget. Long-press the home screen > Widgets > AAPS >
      "AAPS kusi" and place it 5 x 2; it starts with the 3.4 tint. Remove the old one if not wanted.
14. **Fresh export** from version 4, copied to the Mac. Juggluco: untick the test app, uninstall "AAPS 4 Test" (this also
    removes its TEST widgets on the home screen, id 17, and in LockStar, id 18). Claude restores the phone setting
    `stay_on_while_plugged_in` to 0.

## Stop conditions (do not close the loop)

- The app crashes in a loop at start. Do NOT uninstall or clear data: Claude pulls the logs first.
- `Insulin migration` says `NO_LEGACY_DATA` or `GUESSED_DIA`.
- No profile, or wrong profile, or IOB 0 although there was insulin on board.
- Smoothing is not UKF (replay: SMB decisions about 77 % higher without it).
- Simple mode is on (max IOB would be recalculated to about 17 U).
- Readings do not arrive.

## Rollback (emergency only, rehearsed on the emulator)

Android refuses 3.4 over version 4 data, so: uninstall phone and watch app, install the 3.4.2.6 pair from
`/Users/markus/dev/autoisf/dist` or the pulled APK, skip the wizard, set a master password FIRST, choose the AAPS folder,
import the export from step 3, restart. Then by hand: profile switch, new pod. History and IOB are gone:
keep the loop open until the insulin on board is known again (6 h).

## Known differences to today (accepted or to watch)

- About a quarter of loop decisions differ slightly from 3.4 with UKF on; totals within a few percent in the replay.
- Low temp after an SMB is calculated the other way round (official 4.0 behaviour).
- mmol factor 18.01559 instead of 18.0.
- Dash: for 3 h after a daylight-saving change manual bolus and temp basal are refused (next: 28 March 2027).
- Widget quick bolus is switched off until tested on the device.
- Widget texts follow the phone language (German), the AAPS app itself stays English. Watch bolus confirm screens mix the
  phone's English lines ("Bolus: 0.50 U") with the watch's German sections, as in 3.4.
- Lock widget at 192 x 99: the digit size changes between states and COB / temp target never show there (same as 3.4).
- Objectives never restrict this build.
