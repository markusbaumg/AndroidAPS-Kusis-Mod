# Dosing review: track dosing-guards (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Every section below belongs to one commit on branch `kusi/4.0.0-dosing-guards`. The commits are independent of
each other: each one can be merged or left out alone. Nothing here is merged before the owner approves it.

Each section says: what, why, effect on dose, how to revert.


## (a) SMB delivery ratio default 0.2

Commit subject: `DOSING: restore the SMB delivery ratio default 0.2 of AutoISF 3.2.1`

**What.** `DoubleKey.ApsAutoIsfSmbDeliveryRatio` (`openapsama_smb_delivery_ratio`) gets its default back: 0.2
instead of 0.5. One value in `core/keys/.../DoubleKey.kt`. Min 0.1, max 1.0 and the key name are unchanged.

**Why.** AutoISF 3.2.1 (`upstream/3.4.2.6+aisf3.2.1`) and the installed kusi build have 0.2. AAPS 4.0.0 has 0.5
(stock oref "half of the requirement"), and the port inherited it.

**Effect on dose.** The value is the share of `insulinReq` that one SMB delivers
(`microBolus = min(insulinReq * smb_ratio, maxBolus)`), when the BG range of the variable ratio is 0. The default
is used in two cases only: (1) the key was never saved, (2) simple mode is on (`defaultedBySM`). In both cases
each SMB becomes 0.2/0.5 = 40 % of what the unpatched port would give: less insulin per SMB, the rest follows in
later runs or as temp basal. A saved value is not touched. With `fullLoop` the larger of this value and the
interpolated one is used, so the default also acts there. Not changed: `smb_delivery_ratio_min` and `_max`
(0.5 in 3.2.1 too) and `smb_delivery_ratio_bg_range` (0).

**Not done on purpose.** The settings text still says "Default value: 0.5". It said so in 3.2.1 as well (the text
was never adapted there); changing a translated core string is outside this track.

**How to revert.** `git revert` this commit, or set the line back to `defaultValue = 0.5`. Safer in any case: save
the value explicitly in the AutoISF settings after the update (plan section 8, "Settings").

**Test.** `core/keys/src/androidHostTest/.../kusi/KusiSmbDeliveryRatioDefaultTest.kt` (fails with 0.5).


## (b) half_basal_exercise_target: migration to mg/dL and range guard

Commit subject: `DOSING: migrate half_basal_exercise_target to mg/dL and guard its range on read`
(with its `fixup!` commit).

**What.** Two parts, both for the key `half_basal_exercise_target`.
1. A one-time migration (`KusiHalfBasalTargetMigration`, hooked at the end of `PreferenceMigrations.migrate`, so
   it runs at start-up and on a settings import). It applies the reading rule of 3.4 (`below 36 = mmol/L, times
   18.0; otherwise mg/dL`), rounds, and stores a whole mg/dL number. A result outside 120..200 mg/dL removes the
   key (default 160) and logs a line. A whole number inside 120..200 is never touched again.
2. A range guard where the AutoISF plugin reads the value (`KusiHalfBasalTarget.guarded`, hooked in
   `OpenAPSAutoISFPlugin.getHalfBasalExerciseTargetMgdl`): outside 120..200 mg/dL gives 160 and a log line in
   every run. That function is the only reader; its result goes to the IOB array and to `determine_basal`.

**Why.** In AutoISF 3.2.1 the key is a unit-aware double. Code reading showed two stored forms: the 3.4 settings
screen saves the value converted to mg/dL as a Float (`AdaptiveUnitPreference.persistString`), and a plain
`put` or an older value can be in user units. 3.4 read both by magnitude. In 4.x the same name is an `IntKey`
in mg/dL, read without any range check:
- a Float (162.0) or the text "162.0" is not a whole number, so 4.x silently uses the default 160: the owner's
  value is lost without a message;
- the text "9" or the whole number 9 is read as 9 mg/dL.

**Effect on dose.** Only with "high temp target raises sensitivity" on and a temp target above 100 mg/dL (and
the mirror case with low temp targets). The formula is `c = half_basal_target - 100`,
`ratio = c / (c + target - 100)`. With 9 mg/dL `c` is -91, the product test `c * (c + target - 100) <= 0`
or the cap then gives the autosens maximum (up to 1.5): basal and ISF are set for MORE insulin during exercise
instead of less (correct with 162 and target 140: ratio 0.61). After this commit a 3.4 value keeps the mg/dL
value 3.4 dosed with, to the nearest whole number (8.9 mmol/L was 160.2, is now 160). The owner's stored value
is not known (plan, "Unverified"); if it is the Float form, the unpatched port would have used 160 instead.
A value that 4.x users saved (whole number 120..200) is unchanged.

**Limits of this.** Rounding to whole mg/dL (at most 0.5 mg/dL off). A value outside 120..200 in either unit is
not rescued but replaced by 160. `PrepareGraphDataRunner` (prediction graph only) uses the constant 160 as in
the stock port; not changed. Simple mode still returns the default.

**How to revert.** `git revert` this commit: removes both hooks and the two new files. A value that was already
migrated stays a valid whole mg/dL number for the stock port, so the revert needs no data repair.

**Tests.** `implementation/.../migration/kusi/KusiHalfBasalTargetMigrationTest.kt` (the two tests through
`PreferenceMigrations.migrate` fail without the hook), `plugins/aps/.../kusi/KusiHalfBasalTargetTest.kt`
(the plugin test with a stored 9 fails without the hook: it gets 9). The file scan
`app/src/testFull/.../RawPreferenceStoreScanTest.kt` lists the new migration file with its reason (it reads the
store it is handed, like `PreferenceMigrations`; without the entry that test fails).


## (c) Watch steps: not-worn and start-up guards, default source phone

Commit subject: `DOSING: guard watch steps like phone steps and make the phone the default step source`
(with its `fixup!` commits; squash them into it, or drop them together with it).

**What.** Four changes to the activity monitor of the AutoISF plugin, all in `KusiWatchSteps` (new file
`plugins/aps/.../kusi/KusiWatchSteps.kt`) with thin hooks in `OpenAPSAutoISFPlugin`:
1. Not worn: steps of a watch with no step in the last 15 minutes (`last5 + before5 + before10 == 0`) switch the
   activity monitor off for the run, like a phone that did not move for 15 minutes. Log line "Activity monitor
   disabled: watch seems not to be worn for the last 15m (no steps)".
2. Start-up: steps of a watch with at most 200 steps in the last hour switch inactivity detection off while the
   watch has been counting for less than 60 minutes, like the phone in the first 60 minutes after the app
   started. "Counting since" is read from the stored step records of the last 75 minutes (records of the phone
   left out) and is the later of two points:
   - the first break longer than 10 minutes between two records (10 minutes is the age up to which the port
     uses watch steps at all): a watch that was off, out of range or not sending;
   - the newest counter reset: a record whose windows hold fewer steps than an older record proves a running
     counter must have. A newer 60-minute window covers the older 30-minute window when the two records are at
     most 25 minutes apart (30 would be exact; the rest is room for the 5-minute blocks of the watch), and a
     newer 180-minute window covers the older 60-minute one up to 115 minutes apart. A Wear OS watch whose
     `StepCountListener` is created again (watch app or service restarted, watch rebooted) sends again after
     40 seconds, so it leaves no break, but its windows start from 0: that is what this sees. Window pairs a
     source does not fill (the longer window holds less than the shorter), records of other devices and the
     day-total form of a Garmin watch face (no windows) are never compared.
   Log line "Activity monitor initialising for N more minutes (watch steps): inactivity detection disabled".
3. Automatic (step source 2) takes the watch only when it is fresh (as before), worn, and has been counting for
   60 minutes (point 2); otherwise the phone, with the phone's own guards, which is what AutoISF 3.2.1 did all
   the time. Zero steps of a watch, and windows that lack the steps from before the watch's start, therefore
   never replace the steps of the phone. APS log line "KUSI: step source automatic: the watch has been counting
   for N of 60 minutes, the steps of the phone are used".
4. `IntKey.ActivityMonitorStepSource` default 2 (automatic) becomes 0 (phone). The settings summary (English and
   German; no other translation of it exists) names the new rules.

**Why.** AutoISF 3.2.1 and the installed kusi build read the steps of the phone only, and trust them only when
the phone moved in the last 15 minutes and the app has been running for an hour (or the hour has more than 200
steps). The port added watch steps (`ActivitySteps.kt`) and exempted them from both guards. A watch that is not
worn reports zeros; a watch whose step listener was just created again reports windows that lack every step from
before (the Wear OS `StepCountListener` keeps its counts in memory only). Both read as inactivity. With automatic
as the default this reached every user with a paired watch, the owner included: the key does not exist in 3.4,
so the default applies after the update.

**Effect on dose.** The activity monitor sets `activityRatio`, which multiplies the sensitivity ratio:
inactivity `1 + 0.2 * inactivity_scale_factor` (last hour < 50 steps) or `1 + 0.1 * ...` (<= 200 steps), that is
up to +20 % insulin with the scale factor 1.0 (more with a larger factor); activity `0.85` or `0.7` (less
insulin). After this commit:
- Owner after the update (setting never saved): steps from the phone, exactly as on 3.4. Watch and automatic stay
  selectable.
- Watch only, watch not worn: 1.0 instead of up to 1.2 (less insulin than the unpatched port).
- Watch only, watch in its first hour of counting (after a break of more than 10 minutes, or after a restart
  that lost steps) with at most 200 steps: inactivity is not detected, 1.0 instead of 1.1 / 1.2 (less insulin).
  With more than 200 steps nothing changes: activity is judged on the windows the watch has; they can only lack
  steps, so activity is never detected more strongly than whole windows would show.
- Automatic, watch not worn or in its first hour: the phone's result instead of the watch's, as on 3.4. Against
  the unpatched port this is less insulin where the watch's empty or incomplete windows read as inactivity, and
  MORE insulin where the watch saw a walk the phone did not (phone not carried, or counting less in a bag):
  then 1.0 or the phone's ratio instead of 0.85 / 0.7.
- Also switched off (as with the phone): a worn watch that counted no step for 15 minutes, for example at a
  desk or asleep. Inactivity is then not detected (1.0 instead of 1.1/1.2), and an activity reduction from a walk
  that ended 15 to 30 minutes ago (`last30 > 1500` with 15 still minutes) is lost: 1.0 instead of 0.85/0.7, i.e.
  MORE insulin than the unpatched port in that one case. The phone guard of 3.4 behaves the same.
- Activity detection is never switched off by the start-up guard (with at most 200 steps in the hour none of its
  thresholds can be reached). Nothing changes for phone steps, nor for a worn watch that sends continuously
  (Wear OS: every 40 seconds) and has been counting for an hour.

**Limits of this.**
- Only a reset that lost steps can be seen. When the windows before the restart were empty, nothing was lost and
  the windows after it are right. A restart in the middle of a walk can hide the reset when the first new
  windows already hold more steps than the old ones; the windows then lack at most the steps of the hour before.
- A watch that keeps sending while it lies on the charger and is then put on again is not seen as a start: the
  not-worn guard covers the time it lies there, but afterwards its windows contain those zeros, which are not
  the wearer's inactivity. The phone guard of 3.4 has the same gap (a phone picked up after an hour on the table).
- Garmin, window form: nothing is stored when all windows are 0. After three hours without a step there is no
  record: watch only gives "no steps from the watch" (monitor off), automatic gives the phone, as before; the
  first record after that starts a new hour (a break).
- Garmin, day-total form (`steps=` only): a record is stored only when steps were counted since the last total.
  For a wearer who sits a lot, the records are often more than 10 minutes apart, so the watch is rarely
  "counting for an hour": in watch-only mode inactivity detection is then off most of the time (1.0 instead of
  1.1 / 1.2, less insulin than the unpatched port), in automatic mode the phone is used most of the time (as on
  3.4). The guard cannot tell "no steps" from "not connected" in that form; the direction is less insulin, or
  the 3.4 behaviour.
- A source whose windows do not agree with each other, or a jump of the watch clock, can look like a reset. The
  start-up hour then begins again: no inactivity detection (watch only) or the phone (automatic). Same direction.

**Loop timing.** `monitorSteps` reads the stored step records of the last 75 minutes instead of 61, still one
query, for watch and automatic only (`watchSteps` gives the same result from them; test). The start-up guard in
`activityMonitor` reads them once more, only for watch steps with at most 200 steps in the hour. The reset check
compares the send times of those records with each other in memory (about 110 send times, at most some 6000
comparisons per run). Phone steps cause no query. No other input or timing of the loop changes.

**How to revert.** `git revert` this commit together with its fixups (removes the hooks, the new file and its
test, puts the default, the 61-minute query and the two texts back). Without a revert, the owner can choose
watch or automatic in the settings; the guards then still apply.

**Tests.** `plugins/aps/.../kusi/KusiWatchStepsTest.kt` (23 tests):
- through `OpenAPSAutoISFPlugin.activityMonitor`: unworn watch, watch sending for 20 minutes, watch after a break,
  and a watch restarted 20 minutes ago without a break give 1.2 without the hooks (the last one also with the
  first version of this commit, which looked for breaks only) and 1.0 with them; 70 minutes after the restart
  1.2 again; a worn watch with an hour of records still 1.2 / 1.1; activity still 0.7 / 0.85; phone steps (with
  the phone counting as carried, so the run reaches the hook) read no records;
- through the private `monitorSteps` (called by reflection, as `invoke` calls it): automatic takes the phone for
  a worn watch counting for 20 minutes (the watch without the fix) and the watch after 75 minutes; watch-only
  still takes the watch; one query of the last 75 minutes;
- the rules: `notWorn`, `choose`, `counterReset` (covered windows, empty windows, unfilled windows, other
  devices, day-total form), `minutesSending` (breaks, resets, the longest record of a send time), `startUpLog`.
`core/keys/.../kusi/KusiStepSourceDefaultTest.kt` fails with the default 2.


## (d) Automation states: set-state fails safe

Commit subject: `DOSING: let setting an undefined automation state fail safe in the APS run and in automations`

**What.** A new helper `KusiAutomationState.setIfDefined` (new file
`core/interfaces/.../automation/kusi/KusiAutomationState.kt`) calls `AutomationStateInterface.setState` and, when
that throws, logs a warning and returns false. Two callers use it:
1. `OpenAPSAutoISFPlugin.activityMonitor`, where the run sets `query_got_up` = `query_it` (while `Sleeping` is
   `True` and the steps of the last 30 minutes all fall in the last 15, `last15Sum == last30`). Without a defined `query_got_up`
   state (or without the value `query_it`) the run now logs "Automation state "query_got_up" not set ..." and
   goes on.
2. The automation action "set state" (`ActionSetAutomationState.doAction`): an undefined state or value gives a
   failed result with the comment INVALID and changes no state, instead of an exception.

**Why.** `AutomationStateStore.setState` (and the 3.4 `AutomationStateService.setState` it was ported from)
accepts only states and values defined before and uses `require`, i.e. it throws `IllegalArgumentException` for
anything else. In 3.4 and in the port nobody catches it: in the APS run the exception leaves
`OpenAPSAutoISFPlugin.invoke` and the loop run (`LoopPlugin` calls `usedAPS.invoke` without a catch), in the
automation it goes into the coroutine that runs the actions. A rule written for a state that was renamed or
deleted later, or a settings import without the states, is enough.

**Effect on dose.** With defined states: none; the same call is made and the activity ratio is the same (test
"sleeping with a query_got_up state").

APS run, with `Sleeping` = `True`, no `query_got_up` state (or no value `query_it`) and that step condition
(no step between 15 and 30 minutes ago): before, every such loop run ended with the exception, so no new temp
basal and no SMB were decided while the condition lasted (the pump went on with what it ran); now the run
completes and doses exactly as it would with the state defined, i.e. the loop is back to normal dosing, which
can be more or less insulin than the stalled state.

Automation, a rule whose "set state" action names an undefined state or value, with its conditions true. Before,
the `IllegalArgumentException` left `doAction` and `AutomationRuntime.runEvent`:
- the actions after it in the same rule did not run;
- no rule after it ran in that pass of `processActions`, and the rule's `lastRun` was not set, so the next pass
  ran it, and failed, again;
- the exception left `processActions` into the coroutine that had called it: the 150-second timer loop
  (`newScope.launch { while (isActive) { processActions(); delay(150.seconds) } }`), the charging and network
  collectors (`onEach { processActions() }.launchIn(newScope)`), or a `scope.launch { processActions() }` of the
  new-BG, location and BT subscriptions. That scope is `Dispatchers.Default + SupervisorJob()` without a
  `CoroutineExceptionHandler`, so the exception ended that loop or collector and went on to the thread's default
  handler, which on Android ends the process (the port says so itself in the comment on
  `PluginBase.pluginScope`; the phone app sets no default handler of its own). AAPS, and the loop with it, was
  gone until Android started it again, and the rule failed again on its first pass while its conditions held;
- the other callers of `processEvent` (for example a user action sent from the watch) got the exception too.

After this commit the action gives a failed result ("▼ ... INVALID" in the automation log) and changes no state.
The other actions of that rule and the rules after it run again: temp targets, profile switches, SMB and loop
actions, so the dosing those rules were written for comes back, and the app keeps running. Not verified on a
device: the end of the process (the host tests show only the exception leaving `doAction`).

**How to revert.** `git revert` this commit (two hooks and the helper with its tests). Data are not touched.

**Tests.** `plugins/aps/.../kusi/KusiSleepStateTest.kt` (2 of 4 tests throw `IllegalArgumentException` without
the hook), `plugins/automation/.../actions/kusi/KusiActionSetAutomationStateTest.kt` (2 of 3 throw without the
hook; it uses the real `AutomationStateStore`).


## (e) SMB minutes above the max are read unclamped (test only)

Commit subject: `DOSING: pin that SMB minutes above the port's limit are read unclamped (test only)`

**What.** Only a test, `implementation/.../sharedPreferences/kusi/KusiSmbMinutesUnclampedTest.kt`, through the real
`PreferencesImpl`. No code and no limit changes. It pins:
- the limit of the port is 120 minutes for `smbmaxminutes` and `uamsmbmaxminutes` (the kusi 3.4 build has 600);
- a stored 300 / 600 is read as 300 / 600, both in the typed form of the device store and in the text form of a
  settings import;
- values inside the limit are read as they are; only simple mode gives the default 30 (`defaultedBySM`).

**Why.** The owner's 3.4 values can be above 120, and the task is to know what the port does with them, not to
change it. `PreferencesImpl.get(IntPreferenceKey)` does not clamp to `min`/`max` (it clamps only calculated
doubles); the limit is enforced by the settings screen when a value is entered.

**Effect on dose.** None from this commit. What it documents: after the update a stored value above 120 goes
unchanged into `maxSMBBasalMinutes` / `maxUAMSMBBasalMinutes` (`OpenAPSAutoISFPlugin`, profile build) and from
there into `maxBolus = round(smb_max_range * current_basal * minutes / 60, 1)` in `determine_basal`. SMBs can
therefore be as large as on 3.4 (with 300 minutes and 1 U/h basal: 5 U per SMB, times `smb_max_range`).
Not covered by a test (needs the device): whether the Compose settings screen shows such a value, or clamps it
to 120 when the owner opens and saves the screen; after such a save the SMBs would be capped at 120 minutes.
The owner has to decide whether 120 is meant to apply (plan 7.5).

**How to revert.** `git revert` this commit (removes the test only).

**Test.** The test passes before and after this commit by design: it pins current behaviour. It fails if the port
starts to clamp or to reject such a value.


## (f) AutoISF division-by-zero fallbacks

Commit subject: `DOSING: pin that the kusi division-by-zero fallbacks are not needed in the port (test only)`
(with its `fixup!` commit).

**What.** No fallback is ported: in a loop run of the port none of the six divisors can reach zero, or a value the
fallback would catch. This commit only adds `plugins/aps/.../kusi/KusiDivisionGuardsTest.kt`, which runs what can
be run directly (see Test).

The kusi 3.4 build (commit `028e5d39c7`, "Kusi adaptations for 3.4.0") has six fallbacks in
`DetermineBasalAutoISF`. Each one against the port (`plugins/aps/.../openAPSAutoISF/DetermineBasalAutoISF.kt`):

| spot (port line) | kusi fallback | divisor in the port | reachable in a run? |
|---|---|---|---|
| `totalCA = totalCI / csf` (568) | `csf > 0` else 0 | `csf = sens / carb_ratio`, and `sens` is `variable_sens`: `OpenAPSAutoISFPlugin` always calls `determine_basal` with `autoIsfMode = usingDynamicIsf()`, which is `true`. The plugin aborts the run before `determine_basal` unless profile ISF, carb ratio and autosens ratio are finite and above 0, and `variable_sens` too (`invalidInputs`, plugin line 367). | no (test) |
| `remainingCIpeak = ... / (remainingCATime / 2)` (576) | `remainingCATime > 0` else 0 | `3 / sensitivityRatio`, or with carbs the larger of that and `COB / 20`, plus `1.5 * lastCarbAge / 60` with `lastCarbAge >= 0` (the meal data only take carbs up to now). At least 1 h even with an autosens maximum of 3, as long as `sensitivityRatio` is above 0 (below). | no (test, for the ratio) |
| `fractionCarbsLeft = mealCOB / carbs` (772) | `carbs > 0` else 0 | already guarded the same way in AAPS 4.0.0 | already in 4.0.0, skipped |
| `blendPct = (minZTGuardBG - threshold) / (target_bg - threshold)` (819) | `target_bg > threshold` else 0.5 | the branch runs only for `threshold <= minZTGuardBG < target_bg`, so `target_bg - threshold > 0` whenever it runs | no (by the branch condition; the test only runs the lowest target, where the branch cannot run) |
| `carbsReq = round((... ) / csf - COB)` (962) | `csf > 0` else 0 | as the first row; besides, `round()` of the port turns a non-finite value into 0 (with a console token), the same result as the fallback | no |
| `roundSMBTo = 1 / bolus_increment` (1157) | step > 0 else 10.0 (0.1 U) | `pumpDescription.bolusStep`: 0.1 after `PumpDescription.resetSettings()` (called from `init`), and `fillFor` takes the step of the pump type: at least 0.01 for every type that can be chosen (the record tags `USER` and `CACHE` have none and are filtered out of the virtual pump's list); Omnipod Dash 0.05 | no (test) |

`sensitivityRatio` is above 0 in every branch as long as the scale factors are in their settings range (0 to
1.5): autosens ratio (checked above 0), the exercise formula only when `c * (c + target - 100) > 0` and otherwise
`min(1.5, autosens_max)`, activity `min(autosens, 1 - 0.3 * factor)` or `min(autosens, 1 - 0.15 * factor)`
(at least 0.55), inactivity `max(...)` capped at `autosens_max`.

**Outside the settings range (owner decision, not part of this item).** `activity_scale_factor` and
`inactivity_scale_factor` are read without a range check, like the SMB minutes in (e); only the settings screens
of 3.4 and 4.x limit them to 0..1.5. A stored activity factor above 1/0.3 = 3.33 (full activity) or 1/0.15 = 6.67
(partial activity), possible only by editing an export, makes the activity ratio and with it `sensitivityRatio`
0 or negative (an inactivity factor cannot: inactivity takes the larger of autosens and its ratio). Then:
- `autoISF()` returns a variable ISF of `sens / ratio` or `sens / (autoISF factor * ratio)`: negative, 0 after
  rounding, or infinite. The input check rejects it and the run ends before `determine_basal` (test). The kusi
  fallbacks are not reached. The loop then makes no new decision while activity is detected; the pump goes on with
  what it runs.
- One exception, by code reading: with the ratio exactly 0 (a factor for which `1 - 0.3 * f` is exactly 0.0, for
  example 3.3333333333333335) and BG low enough for the branch that caps the ISF at 720 (`bg_ISF < 1`), the
  variable ISF is 720, the check passes, and `determine_basal` runs with `sensitivityRatio` 0: basal 0,
  `remainingCATime` infinite, `totalCI` NaN when `ci` is 0. The kusi fallbacks would not catch that either:
  `csf = 720 / carb_ratio > 0` and `remainingCATime = Infinity > 0`.
- The reviewer's case, `determine_basal` with `autoIsfMode = false`, happens only when it is called directly
  (tests). There `csf` and `remainingCATime` would go negative, and the kusi `csf > 0` and `remainingCATime > 0`
  fallbacks would put 0 in; with a ratio far enough below 0 the rounded `sens` is 0 and `totalCI / csf` a true
  division by zero. The earlier text of this section ("`csf > 0` holds for an infinite ISF") was right only for a
  ratio of exactly 0.

So the two fallbacks are not reachable in a run, and they would not make such a run sane if they were (basal and
ISF stay negative). The fix for the cause is a range guard where the two factors are read (like the one in (b)),
as its own DOSING item. It is not made here: this track may change only items (a) to (g). Owner decision.

**Effect on dose.** None; no code changes. For the record: if a bolus step of 0 ever came in, the port would
give no SMB at all (the bolus is NaN and fails `microBolus > 0`), the kusi build would have rounded to 0.1 U and
given one. The test pins the port's (safer) behaviour.

**How to revert.** `git revert` this commit together with its fixup (removes the test only).

**Test.** Passes before and after by design (documents current behaviour), 5 tests:
- with a bolus step of 0 no SMB and only finite values (normal and AutoISF mode; the same scenario with 0.1 gives
  an SMB);
- the lowest target (min_bg = max_bg = 40 mg/dL, where target and threshold are equal and the blend branch cannot
  run): only finite values for BG 39 to 200. This does not run the `blendPct` division; it is safe by its branch
  condition;
- the AutoISF plugin runs in AutoISF mode (`usingDynamicIsf()` is true), and an activity ratio of -0.2 (factor
  4.0) or 0 gives a variable ISF that the input check rejects, with AutoISF weights off and on; the control with
  0.7 is accepted.


## (g) Libre correction keys fslCal_Slope / fslCal_Offset migration

Commit subject: `DOSING: migrate the Libre correction fslCal_Slope / fslCal_Offset of AutoISF 3.2.1 once`
(with its `fixup!` commits; squash them into it, or drop them together with it).

**What.** A one-time migration (`KusiLibreCorrectionMigration`, new file, hooked into `PreferenceMigrations.migrate`
after `tidepool`, so it runs at start-up and on a settings import; the hook passes `dateUtil.now()`). When any of
the old keys is there:
- At start-up, `fslCal_Slope` / `fslCal_Offset` are copied to `bgsource_correction_slope` /
  `bgsource_correction_offset` only when 3.4 applied them to the sensor in use, i.e. all of: not neutral (slope
  1.0 and offset 0), 3.4 not in simple mode (`simple_mode`, default true as in 3.4), neither new key exists yet
  (a value set in the port wins), and `fsl_last_time_raw` is recent: at most 3 hours before this start and at
  most 10 minutes after it.
- From an import file (`FileKeyValueStore`) nothing is copied: the file cannot show whether the sensor of this
  phone goes through the correction. The same when `fsl_last_time_raw` is missing, not above 0, or not recent.
  In these cases the values the migration would have written (in mg/dL, clamped) are logged as a warning with
  "set slope ... and offset ... mg/dL in the BG source settings by hand".
- The offset becomes mg/dL: times 18.0 (the factor 3.4 used) when `units` is anything but `mg/dl` (the 3.4
  rule), rounded to 0.01. Slope outside 0.5..1.5 and offset outside -50..+50 mg/dL are clamped to the limits of
  the port, with a warning. A neutral part (slope 1.0 or offset 0) is not written; the port's default is the same.
- All old keys are then removed: `fslCal_Slope`, `fslCal_Offset`, `fsl_exp1_factor`, `fsl_last_time_raw`,
  `fsl_last_raw`, `fsl_last_smooth`, `fsl_cal_start_time`, `calibration_stops_SMB`, `calibration_end`,
  `Calibration_Duration`. Every decision is logged with the old values (tag CORE, "KUSI: Libre correction").
- A slope or offset that is not a number (or NaN) is left in place with a warning, nothing is copied or removed,
  and the next start tries again.

**Why.** On 3.4 the correction changed the BG the loop doses on. The port has the same fixed correction under
new names, so without the migration an owner with a correction would dose on uncorrected values after the
update.

Why "recent": `fsl_last_time_raw` is the time of the last value that went through the 3.4 correction path. 3.4
wrote it for every value without raw from `Libre2`, `Libre2 Native`, `Libre3` or `G7`, also with a neutral
correction and in simple mode, and never cleared it. A stale one only shows that some value took that path once;
the source may have changed since (another sensor, or a source that sends raw now). The port applies the
correction to every xDrip value, so a stale positive offset would raise every BG the loop doses on, by up to
+50 mg/dL: more insulin. Right after an update in place it is minutes old (Juggluco with Libre 3 sends every
minute), so the owner's case is migrated when BG was flowing in the 3 hours before the update.

**Effect on dose.** For a migrated correction: every value that comes in through xDrip (Juggluco) is stored as
`max(40, value * slope + offset)`, the same BG basis 3.4 used for corrected values, apart from the points below.
Example: offset +1.5 mmol/L becomes +27 mg/dL; without the migration the loop would see 27 mg/dL less (less
insulin), with a negative offset more (more insulin). Nothing changes when the old values were neutral, when 3.4
was in simple mode, when no value went through the 3.4 correction in the 3 hours before the start, or on an
import: then the loop doses on uncorrected values until the owner sets the logged values by hand.

**What cannot be migrated (owner decision where it matters).**
- A correction from an import file, or one whose last corrected value is older than 3 hours: logged, to be set
  by hand.
- `fsl_exp1_factor` (exponential smoothing of the corrected values, 1.0 = off): the port has no such smoothing.
  A factor below 1.0 is logged as a warning; with it, 3.4 stored smoothed values, the port stores unsmoothed
  ones (a smoothing plugin such as UKF can be chosen instead).
- The calibration window (`calibration_stops_SMB`, `calibration_end`, `Calibration_Duration`,
  `fsl_cal_start_time`): 3.4 stopped SMBs for 20 minutes after a calibration was triggered. Gone in the port.
- The stored last values `fsl_last_raw`, `fsl_last_smooth`, `fsl_last_time_raw`: state of the smoothing only.
- The scope: 3.4 corrected only values without raw (`EXTRA_RAW == 0`) from sources tagged `Libre2`,
  `Libre2 Native`, `Libre3` or `G7`. The port corrects every xDrip value, also in simple mode and also in
  Nightscout. A recent `fsl_last_time_raw` proves that the source in use took the 3.4 correction path within the
  last 3 hours, not that every value did. To check on the device: the 3.4 log has a line "Calibration json:" for
  every corrected value.
- Offsets beyond +-50 mg/dL (more than about +-2.8 mmol/L): clamped, so the BG basis differs by the excess.

**How to revert.** `git revert` this commit together with its fixups removes the migration and the hook. It does
NOT undo a migration that already ran: the copied values stay in `bgsource_correction_slope` / `_offset` and the
port keeps applying them, and the old keys are gone (their values are in the log). To undo the effect, set slope
1.00 and offset 0 in the BG source settings.

**Tests.** `implementation/.../migration/kusi/KusiLibreCorrectionMigrationTest.kt` (23 tests). The test through
`PreferenceMigrations.migrate` with the device store fails without the hook (slope reads 1.0 instead of 1.1);
the four tests of the recency and import rules fail without those rules (they copy); the others pin each rule
above (units, simple mode, no `fsl_last_time_raw`, 3 hours exactly, existing new key, clamping, typed forms,
text forms of an import, not a number, smoothing report, runs once). The file scan
`app/src/testFull/.../RawPreferenceStoreScanTest.kt` lists the new file with its reason (it reads the store it
is handed, like `PreferenceMigrations`).
