# My setup

This is how I run Kusi's Mod (AAPS 4.0.0 + AutoISF 3.2.1) every day, as of 28 November 2026.

> **One person's setup, not a recommendation.** These values are tuned to one body and one routine.
> They are not medical advice. Read the safety notice in the [README](../../README.md) first.

Units are mmol/L. Values in brackets are mg/dL, the unit the code compares in.

## 1. Devices and data

| Part | What I use |
|---|---|
| Phone | Samsung Galaxy S24, Android 16 |
| Watch | Samsung Galaxy Watch5 Pro with the watch app of this mod. Phone and watch app are always installed as a pair. |
| Pump | Omnipod DASH |
| CGM | FreeStyle Libre 3 Plus → Juggluco (1-minute readings) → AAPS, BG source "xDrip+" (Juggluco's broadcast), UKF smoothing |
| xDrip+ | Runs beside AAPS to show the curve, not in the loop chain. AAPS sends its status line to it. |
| Nightscout | AAPS uploads through NSClient v3. It takes no carbs, insulin or temp targets from Nightscout. |
| Remote meal bolus | Home Assistant, paired through AAPS 4 client control with the "Meals" role |
| On the wrist | Watch face [AAPS Orbit](../../KUSI_CHANGES.md#watch-faces-aaps-halo-aaps-glass-aaps-orbit-4x) with the bolus ball, Wear control on |
| On the phone | [Lock-screen widget](../../README.md#lock-screen-widget) in Good Lock LockStar, [home widget "Luft"](../../KUSI_CHANGES.md#home-widget-luft-4x) |

## 2. Loop and algorithm

| Area | My values |
|---|---|
| Loop | Closed loop. Loop interval 1 min, so the loop runs on every Libre reading. |
| Algorithm | AutoISF 3.2.1 ("Enable AutoISF" on). Sensitivity plugin Oref1, autosens off. |
| Profile | One main profile, target 5.0 (90) all day. Lyumjev insulin curve (peak 45 min), DIA 6 h. |
| Limits | Max IOB 7 U, max basal 3 U/h, safety multipliers 7 (max daily basal) and 10 (current basal), max bolus 6 U |
| SMB and UAM | Both on. SMB interval 1 min. Max minutes of basal to limit SMB 240, UAM 240. Carbs-required threshold 5 g. Max absorption time 6 h. |
| SMB on or off | "Enable SMB on even target" on (see the table below) |
| AutoISF weights | autoISF min 0.3, max 1.6. bgAccel 0.11, bgBrake 0.03, pp 0.018, dura 0.7, lower range 0.0, higher range 0.4 |
| iobTH | 80 %: SMBs stop while IOB is above 80 % of max IOB (5.6 U at a 100 % profile) |
| SMB size | Delivery ratio 0.2, min 0.1, max 0.5, BG range 1 (mg/dL), max range extension 1.8. With a range above 0, the ratio runs from min to max over that range above target, so in practice SMBs use 0.5 whenever BG is above target. |
| Temp target effects | High TT raises sensitivity: off. Low TT lowers sensitivity: on, half-basal target 160 mg/dL. It acts only below 99 mg/dL, so none of my targets uses it. |
| Activity monitor | On. Activity scale 1.1, inactivity scale 0 (inactivity never adds insulin), inactivity ignored overnight. It is off while any TT runs. |

Defaults of this mod that my setup depends on: loop interval 1, Objectives off, an SMB-minutes limit
of 600 (stock stops at 120, I use 240), 16 days of history and the loop-not-running alarm after
15 minutes. See [Defaults that differ](../../README.md#defaults-that-differ).

### How the target switches SMB

With "Enable SMB on even target", AutoISF looks at the last decimal of the target in use: the temp
target if one runs, otherwise the profile target. An odd decimal switches SMB off, an even one
switches it on. An even target below 100 mg/dL gets "maximum power" (the larger SMB ratio), from
100 mg/dL on "medium power". While SMB is allowed at all, this rule replaces the other "enable SMB"
switches, including "SMB with high temp target". The zero-temp level (basal stops when BG is below it,
or is predicted to go below it) lies half-way between the target and 40 mg/dL.

| Target | mg/dL | SMB | Power | Zero temp below |
|---|---|---|---|---|
| 5.0 (profile) | 90 | on | maximum | 3.6 |
| 5.5 (TT) | 99.1 | off | minimal | 3.9 |
| 5.6 (TT) | 100.9 | on | medium | 3.9 |
| 7.0 (TT) | 126.1 | on | medium | 4.6 |
| 7.9 (TT) | 142.3 | off | minimal | 5.1 |
| 8.1 (TT) | 145.9 | off | minimal | 5.2 |

More on the odd/even rule and iobTH: [AutoISF v4 guide](../AutoISF-v4-Guide.md#5-using-it-day-to-day).

## 3. Automations

AAPS checks the rules from top to bottom at least once a minute. Only one temp target can run at a
time, and a "start temp target" action runs only when no TT is active. A rule fires again at the
earliest 5 minutes after it last ran. Rules pause while the loop is suspended, and BG rules cannot fire
without fresh CGM data. Button rules appear under Scenes, and only while their condition is true.

| # | Rule | Trigger | Action | Button | Why |
|---|---|---|---|---|---|
| 1 | Export Settings after new Pod | A pod change newer than the last settings export | Settings export, unattended | no | A fresh backup with every pod |
| 2 | Safety: release lower TT | A TT below 5.7 runs, and rule 3's BG condition is true | Stop temp target | no | Frees the TT slot for rule 3 |
| 3 | Safety: prevent hypo <5 or falling | BG ≤ 4.6, or BG < 5.8 with a short average delta below −0.3 per 5 min | TT 7.9 for 30 min | no | Odd: SMB off, and basal stops below 5.1 (3.6 at the profile target) |
| 4 | Preset: TT 7 | The phone connects to one specific Bluetooth device | TT 7.0 for 60 min | no | A higher target while it is connected. Even, so SMB stays on (medium). |
| 5 | Night: BG >6.5, correct with SMB | 23:45 to 08:00 and BG > 6.5 | TT 5.6 for 15 min | no | Even: SMB corrections at night only when BG is up |
| 6 | Night: no SMB | 00:30 to 06:00 | TT 5.5 for 30 min | no | Odd: no SMB in the deep night, temp basals only |
| 7 | Boost 30min | Profile at 100 % | Profile 130 % for 30 min | yes | A short, stronger profile on demand |
| 8 | TT off | A TT runs | Stop temp target | yes | One tap ends any TT |
| 9 | TT8.1 - 6h | No TT runs | TT 8.1 for 6 h | yes | A long high target with SMB off (odd) |

**How the safety rules work together.** Rule 2 uses the same BG condition as rule 3, plus "TT below
5.7" (103 mg/dL). So it ends only my night targets 5.5 and 5.6, or anything lower. Once it has stopped
that TT, rule 3 starts 7.9 in the same run, because its start action now finds no active TT. The
higher targets 7.0, 7.9 and 8.1 are left alone. Without rule 2, a 30-minute night TT could hold the
only TT slot during a low.

**At night,** rule 5 sits above rule 6. When no TT runs and BG is above 6.5, the SMB target 5.6 wins.
A 5.5 TT that is already running keeps the slot until it ends.

## 4. Maintenance

| What | Setting |
|---|---|
| Settings export | Unattended export on, run by rule 1 after each pod change. It uses the password stored by the last manual export, which stays valid for 35 days. |
| History | 16 days kept (the minimum of this mod's setting). The cleanup keeps profile, running-mode and temp-target records that are still in force. |
| Logs | 7 days of hourly archives, at most 500 MB |

## 5. Changed on 28 November 2026

- Removed "Low!" (BG ≤ 3.4 → TT 6.5 for 40 min). It sat above rule 3 and could take the TT slot with
  a lower target. Rules 2 and 3 cover that case now.
- Added rule 2, "Safety: release lower TT".
