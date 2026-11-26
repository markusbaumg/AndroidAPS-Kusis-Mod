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

Commit: not on this branch yet.

_(b) review text comes with its commit._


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
