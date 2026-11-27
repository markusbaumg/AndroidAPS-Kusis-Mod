# Dosing review, round 3: track limits-history (kusi on AAPS 4.0.0 + AutoISF 3.2.1)

Branch `kusi/4.0.0-r3-limits-history`, base `integration/kusi-4.0.0-r2`. Each section belongs to one commit and can
be reverted alone. Nothing here is installed or merged before the owner approves it.

Each section says: what, why, effect with numbers, how to revert, and which test failed before and passes after.


## (1) SMB minutes: upper limit 600 instead of 120

Commit subject: `DOSING: SMB minutes limit 600 as in the kusi 3.4 build (was 120)`

**What.** `core/keys/.../IntKey.kt`: `max` of `ApsMaxMinutesOfBasalToLimitSmb` (`smbmaxminutes`) and of
`ApsUamMaxMinutesOfBasalToLimitSmb` (`uamsmbmaxminutes`) is 600 instead of 120. Two literals, each marked
`KUSI: smb-minutes`. Key names, lower limit (15), default (30), the simple mode rule and all dosing code are
untouched. The kusi 3.4 build has exactly this: `("smbmaxminutes", 30, 15, 600, defaultedBySM = true, ...)` and the
same for `uamsmbmaxminutes` (commit 028e5d39c7, audit row 4).

**Why.** The owner's stored value is 240 for both keys. Round 1 found (and pinned in
`KusiSmbMinutesUnclampedTest`) that the port reads a stored value above its limit unclamped, so the dose did not
change on the update. But the settings screen did not agree with that:

- with a limit of 120 the row is a slider (105 steps), and the slider showed 120 for a stored 240
  (`SliderWithButtons` draws `value.coerceIn(min, max)`): the screen showed a number the loop did not use;
- every value set on the screen goes through `PreferenceIntState`, which stores `value.coerceIn(key.min, key.max)`.
  The first touch of either slider stored at most 120, and 240 could not be set again.

So the cap of every SMB would have been halved by a touch on a settings row, without a message. With the limit at
600 the stored 240 is an ordinary value. The row also changes its form: 15 to 600 are 585 steps, more than the 200
`PreferenceSliderWithButtons` draws a slider for, so the row shows the value ("240") and a tap opens the value
dialog, where the number is typed. The dialog refuses a value outside 15 to 600 (it stays open with the range as
error text); `PreferenceIntState` behind it clamps as before. No slider means no accidental change by a swipe.

**Effect on dose.** `determine_basal` (unchanged, the same line in the kusi 3.4 build and in the port):

    maxBolus = round(smb_max_range_extension * current_basal * minutes / 60, 1)

with `maxUAMSMBBasalMinutes` when IOB is above the insulin the carbs on board need (and above 0), with
`maxSMBBasalMinutes` otherwise. In AutoISF mode the SMB is `min(insulinReq * smb_delivery_ratio, maxBolus)`, rounded
down to the bolus step.

For the owner's basal of 0.15 U/h and `smb_max_range_extension` 1.0:

| minutes | cap per SMB (`maxBolus`) | the cap binds when insulinReq is above (delivery ratio 0.2) |
| --- | --- | --- |
| 30 (default, simple mode) | 0.1 U | 0.5 U |
| 120 (stock limit) | 0.3 U | 1.5 U |
| **240 (owner)** | **0.6 U** | **3.0 U** |
| 600 (new limit) | 1.5 U | 7.5 U |

- **240 minutes, 3.4 build: `round(1.0 * 0.15 * 240 / 60, 1)` = 0.6 U. Port: 0.6 U.** The same number; shown by
  `KusiSmbMinutesMaxBolusTest`, which runs the port's `determine_basal` with basal 0.15, bolus step 0.05, delivery
  ratio 0.2 and gets an SMB of exactly 0.6 U at 240 minutes and 0.3 U at 120, for the SMB and for the UAM minutes.
- **On the update itself nothing changes for the owner**: 240 was read as 240 before this commit too (cap 0.6 U).
  What changes is that it stays 240 when the settings screen is used. Without this commit the cap would drop to
  0.3 U (half) at the first touch of the slider.
- The cap scales with the basal rate of the current hour (`profile.current_basal`, including a profile percentage)
  and with `smb_max_range_extension`: at 0.30 U/h the 240 minutes are 1.2 U, the 600 minutes 3.0 U.
- **What the wider limit newly allows:** values of 121 to 600 can now be set on the screen. At 600 one SMB can be up
  to 1.5 U at 0.15 U/h, five times the stock maximum of 0.3 U, every minute (SMB interval 1). Nobody sets that by
  itself; the stored values are not changed by this commit. The other limits are unchanged and still apply to every
  SMB: `insulinReq * 0.2`, max IOB 7 U (insulinReq is cut to `max_iob - iob`), the iobTH rule of AutoISF for
  full-loop SMBs, and the pump's bolus limits.
- Simple mode: both keys are `defaultedBySM`, the value is 30 whatever is stored. Unchanged
  (`KusiSmbMinutesUnclampedTest`, `KusiSmbMinutesLimitTest`).
- The same two keys are used by the SMB plugin (`OpenAPSSMBPlugin`, also dynamic ISF); the limit is raised for it
  too. The owner runs AutoISF.

**Not changed, to know.** Reading is still unclamped: a stored value above 600 (only possible by editing an export
file) is read as it is, as before for values above 120. A settings sync from a paired AAPS client
(`PreferencesImpl.putRemote`) stores the number it receives without a range check as well, as in stock; the owner
has no paired client.

**Not checked.** The screen was not run on a device (no device in this track). The row and its dialog were run
under Robolectric with the limits of the real keys (`KusiSmbMinutesRowTest`).

**Tests.**

| test | before (limit 120) | after |
| --- | --- | --- |
| `:core:keys` `KusiSmbMinutesLimitTest` (3) | 2 fail | pass |
| `:core:ui` `KusiSmbMinutesSettingsScreenTest` (4): 240 stored as 240, 600 accepted, 601 stored as 600, 14 stored as 15, stored 240 shown as 240 and nothing written on opening | 3 fail | pass |
| `:core:ui` `KusiSmbMinutesRowTest` (7, Robolectric, the row as the screen draws it): stored 240 shown as 240 with no slider, typing 240 and 600 accepted, typing 601 and 14 refused, for both keys | not run before (with 120 the row is a slider: the typing tests cannot pass) | pass |
| `:implementation` `KusiSmbMinutesUnclampedTest` (6): stored 240 read as 240 (typed and as text of an export), simple mode 30 | 1 fails (the limit pin, 120 -> 600) | pass |
| `:plugins:aps` `KusiSmbMinutesMaxBolusTest` (6): 0.6 U at 240, 0.3 U at 120, at most 1.5 U at 600 | pass (does not depend on the limit: it shows the numbers) | pass |

**Revert.** `git revert` the commit, or set the two literals back to 120. A stored 240 is then read as 240 again
until a slider is touched (the state of round 1 and 2). `KusiSmbMinutesRowTest` and the changed tests have to be
reverted with it (same commit).


## (2) History cleanup: records still in force are never deleted

Commit subject: `DOSING: history cleanup keeps the records still in force (profile, running mode, temp target)`

No dosing formula, limit or timing changes. It is listed here because the rows concerned are loop inputs: the
profile of a past moment (IOB of temporary basals, TDD), the running mode and the temporary target. The commit only
ever keeps rows that stock deletes; it never deletes a row stock keeps. It stands on its own (it also closes the
holes for the stock six months) and is the precondition for section (3), which makes the history short.

**What.** `AppRepository.cleanupDatabase` (`database/impl`) deletes rows with `timestamp < than`. For four tables
the time to delete before now comes from the new `database/impl/.../kusi/KusiCleanupProtection`, at four call sites
marked `// KUSI: history-protection` (plus one line that reads the clock). The stock conditions around them are
unchanged.

| table | stock AAPS 4.0.0 (cited from `cleanupDatabase`) | hole | kusi: delete before the earliest of the cutoff and the start of ... |
| --- | --- | --- | --- |
| effective profile switch | `if (...getEffectiveProfileSwitchDataFromTime(than + 1).any { it.originalDuration == 0L }) deleteOlderThan(than)`: all rows stay until a permanent one starts inside the window | then the one that was in force from the cutoff until that newer one goes too: no profile for that stretch | the one in force at the cutoff |
| profile switch | `if (...getProfileSwitchDataFromTime(than + 1).any { it.duration == 0L }) deleteOlderThan(than)` | a permanent one dated in the future counts as "inside the window" and lets the one in force now be deleted; a temporary one in force that started before the cutoff is deleted | the permanent and the temporary one in force now, and those in force at the cutoff |
| running mode | `if (...getRunningModeDataFromTime(than + 1).any { it.duration == 0L }) deleteOlderThan(than)` | "loop disabled" is stored with `Int.MAX_VALUE` minutes, not with 0. When a permanent mode starts inside the window, a "disabled" older than the cutoff is deleted: **the loop would run again** | the permanent and the temporary one in force now, and those in force at the cutoff |
| temporary target | `deleteOlderThan(than)`, no condition | one still running that started before the cutoff is deleted (a scene without an end stores `Long.MAX_VALUE`) | the oldest one still running now |

The kusi 3.4 build had this rule for the effective profile switch (in force at the cutoff), the profile switch and
the running mode (in force now); commit 94e5736dbe, audit row 8. The temporary target and "at the cutoff" for
profile switch and running mode are new here, because AAPS 4 has open-ended temporary records that 3.4 did not have.

**Why it matters for dosing.** `ProfileFunctionImpl.getProfile(time)` reads the effective profile switch in force
at `time` and returns null when there is none. `IobCobCalculatorPlugin` then leaves the record out:
`val profile = profileFunction.getProfile(t.timestamp) ?: continue` for every temporary basal in the DIA window
(`calculateIobToTimeFromTempBasalsIncludingConvertedExtended`, `getCalculationToTimeTempBasals`). So after a
cleanup that deleted the profile of "before the last profile switch", the basal IOB of all temporary basals that
started before that switch is missing until they are older than DIA: IOB too low after high temps (more insulin
than intended), too high after zero temps. `TddCalculatorImpl.sumInterval` returns null for such a day
(`allowMissingData = false`), so the 7 day TDD of dynamic ISF is missing.

When it happens: the previous effective profile switch is older than the kept history, a new permanent one is made
(a profile switch, also with a percentage or time shift, or the end of a temporary one), and the daily cleanup runs
while temporary basals from before the switch are still inside DIA (6 h for the owner), or within the 8 days the
TDD looks back. With six months of history that needs a profile unchanged for six months; with the 14 days of the
3.4 build or the 16 days of section (3) it needs one unchanged for about two weeks, which is the normal case. The
profile cache of `ProfileFunctionImpl` hides it for times already looked up, until the cache is cleared or the app
restarts.

**Effect, numbers.** Rows kept in addition: at most one effective profile switch, and the few profile switches,
running modes and temporary targets between the oldest protected start and the cutoff. No effect on any other
table. For the owner today, with nothing in force older than the cutoff apart from what stock already keeps: no row
more, no dose different. The difference appears only in the situations of the table, and there the loop gets the
input it had before the cleanup ran.

`cleanupDatabase` has three callers: the daily automatic pass (`PeriodicMaintenance`), the "cleanup" button of the
maintenance screen (93 days, fixed) and the full-sync cleanup of the NSClient screen. All three get the protection.

**Checked and left as it is.**

- Boluses, temporary basals, extended boluses, carbs, glucose values, APS results, steps and heart rate have no
  "in force" form that outlives a short history: a temporary basal lasts at most hours, the others are points in
  time. Their lookbacks are listed in section (3).
- The "in force now" queries use the phone's clock (`Clock.System`), as the device status rule of the same function
  does. With a clock that jumped forward a temporary record can look expired; the clock-jump limit of
  `PeriodicMaintenance` (the cutoff moves at most 2 days per pass) still applies, and the "at the cutoff" queries
  do not depend on the clock.
- Invalidated rows are not protected (the queries ask for `isValid = 1`); they are not in force.

**Tests.**

| test | before | after |
| --- | --- | --- |
| `:database:impl` jvmTest `KusiCleanupProtectionDbTest` (9, real SQLite file, through `AppRepository.cleanupDatabase` with a 14 day cutoff): in-force profile switch 40 days old survives (alone: stock rule; with a future-dated one; a temporary one), every time inside the window keeps its profile, a loop disabled 20 days ago stays disabled, a temporary target without an end survives, expired ones are deleted | 5 fail, the 4 marked "stock" and "expired" pass | pass |
| `:database:impl` `KusiCleanupProtectionTest` (6, androidHostTest, queries mocked): the rule alone, and that the result is never later than the cutoff | new | pass |

`jvmTest` of `:database:impl` is the only place where the cleanup SQL runs against a real SQLite (the module's own
comment calls them "desktop tests"; they are plain JVM unit tests of this one module, no desktop app is built).

**Revert.** `git revert` the commit: the four call sites go back to `deleteOlderThan(than)`. Do not revert it while
section (3) is in and the history is set below six months.
