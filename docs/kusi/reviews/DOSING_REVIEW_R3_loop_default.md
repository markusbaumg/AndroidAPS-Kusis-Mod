# DOSING review, round 3: loop interval default 1

**What.** `IntKey.ApsLoopInterval` (`loop_interval`) default 5 -> 1. Range 1..10 unchanged.

**Why.** The installed 3.4 build has no loop interval: it loops on every reading (99.96 % of 9618 one-minute
readings in the measured week). AAPS 4.0.0 introduces the key with default 5. After an in-place update nothing
is stored, so the default applies. With 5 the loop would run on about 20 % of the readings.

**Effect.** With a 1-minute CGM: loop runs and SMB opportunities as on 3.4 (together with the every-reading
trigger change). SMB spacing is still enforced by the SMB interval setting (owner: 1 min) in the SMB gate.
With a 5-minute CGM: none. A value the user saved is always used.

**Found by.** The final review of the merged build (two reviewers, confirmed by a verifier).

**Revert.** Set the default back to 5 in `IntKey.kt`, or set "Loop interval" to 5 in the settings.
