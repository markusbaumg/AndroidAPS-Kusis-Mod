# Switch to AAPS 4 + AutoISF 3.2.1 (kusi): checklist for Saturday 28 Nov 2026

Build: `/Users/markus/dev/autoisf4`, branch `integration/kusi-4.0.0-r3` (plus round 4 if merged), version code 1600.
Installed today: 3.4.2.6+aisf3.2.1, commit `f8722fff3a`, version code 1500.
Nothing in this list is done without the owner's go at that step.

## When

Saturday afternoon, with the current pod still running (owner decision 27 Nov: keep the old pod if it survives).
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
5. **Install phone**: `make install-phone DEVICE=<serial> LOOP_PHONE=yes`. Charger on, screen on, do not close the app.
   First start takes 10 s to 2 min ("Optimizing database").
6. **Install watch** right away: `make install-watch DEVICE=<watch>`. Until then the wrist shows no data.
7. **Check the conversion** (Claude reads the log, owner looks at the screen). All must hold:
   - log: `Moved 636 settings … read back the same` (number may differ slightly, both numbers equal)
   - log: `Insulin migration: 45 min peak, 6.0 h DIA, from RECORD`
   - log: `Migration to DB 33 complete`
   - profile "<your profile>" active, target 5.0, units mmol/L
   - IOB close to the note from step 2 (lower by normal decay)
   - APS = AutoISF, smoothing = UKF, glucose source = xDrip, readings arriving every minute
   - loop still disabled
8. **Settings check** (preferences): simple mode off; max IOB 7.0; SMB minutes 240 (both); SMB delivery ratio 0.2;
   loop interval 1; SMB interval 1; iobTH 80 %; history days 16; activity monitor step source = phone.
   Also: Manage > Authorized clients must show NO client and remote control (hardened mode) OFF. On a fresh
   install simple mode switches it on by default; after the in-place update it must be off, because simple mode is off.
9. **Permissions**: notifications as wanted, battery optimisation off for AAPS, exact alarms, nearby devices (Bluetooth).
10. **First contact with the old pod** (first real pump contact of this build, watch it):
    - Dash tab: refresh the pod status. It must show the same pod (reservoir, time active) without an error.
    - Set a temp basal by hand for 30 min and cancel it. Both must be confirmed by the pod.
    - If both work: the pod survived. Keep it until its normal end and change it in version 4 as usual.
    - If version 4 cannot talk to the pod (no status, errors, "no active pod"): do not retry for long. Remove the pod,
      discard the pod in the app if it still shows one, and activate a new pod in version 4.
11. **Watch**: select Halo, check BG, loop age, IOB. One test bolus request from the wrist, cancelled on the confirm screen.
12. **Close the loop.** Watch the first runs: a run on every reading, temp basal accepted by the pod, SMB delivered and recorded.
13. **Widgets**: place "AAPS kusi" on the home screen (the old one became the stock widget), lock widget if used.
14. **Fresh export** from version 4, copied to the Mac. Juggluco: untick the test app, uninstall "AAPS 4 Test".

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
- Objectives never restrict this build.
