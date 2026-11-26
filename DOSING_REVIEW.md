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
(the plugin test with a stored 9 fails without the hook: it gets 9).


## (c) Watch steps: not-worn and start-up guards, default source phone

Commit: not on this branch yet.

_(c) review text comes with its commit._


## (d) Automation states: set-state fails safe

Commit: not on this branch yet.

_(d) review text comes with its commit._


## (e) SMB minutes above the max are read unclamped (test only)

Commit: not on this branch yet.

_(e) review text comes with its commit._


## (f) AutoISF division-by-zero fallbacks

Commit: not on this branch yet.

_(f) review text comes with its commit._


## (g) Libre correction keys fslCal_Slope / fslCal_Offset migration

Commit: not on this branch yet.

_(g) review text comes with its commit._
