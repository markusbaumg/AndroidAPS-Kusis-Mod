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
