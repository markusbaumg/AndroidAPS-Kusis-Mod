# DOSING review, round 8: Nightscout carbs, the round 6 fix on the 4.x tip

**Status: reviewed (veto review, 30 Nov 2026). Verdict: ship in r16. It needs the owner's go before install.** The
reviewer changed no code.

**What.** Branch `kusi/4.0.0-ns-carbs` (3aaa2b9c62) starts from the public tip 6848cf57c5. It carries the round 6 change with the code unchanged:

- `CA.toNSCarbs()` (`plugins/sync/.../nsclientV3/extensions/CarbsExtension.kt:25-28`) uploads carbs as "Carb Correction" for every amount. Upstream used "Meal Bolus" from 12 g.
- `NSAndroidClientImpl.updateTreatment` (`core/nssdk/.../NSAndroidClientImpl.kt:456-459`, import at :19): a carbs update does not state the eventType.

Both are `// KUSI: ns-bolus` hooks and are listed in `KUSI_PATCHES.md` ("Track ns-bolus"). The cause and the first analysis are in [DOSING_REVIEW_R6.md](DOSING_REVIEW_R6.md).

## Same change as round 6, on an unchanged base

The reviewer re-checked these diffs:

- `git diff caa517c8a0 HEAD` is empty on both hooked files, on both r6 tests and on DOSING_REVIEW_R6.md.
- `git diff 953f410f54 6848cf57c5` is empty on all of these:
  - `plugins/sync/src/commonMain` and `plugins/sync/src/androidMain`;
  - `core/nssdk/src/commonMain`;
  - `implementation/.../bolus`, `implementation/.../queue` and `implementation/.../pump`;
  - `DetailedBolusInfo.kt`, `pump/omnipod`, `SyncNsCarbsTransaction.kt`, `SyncNsBolusTransaction.kt`;
  - the treatment dialog and `core/objects/.../wizard`.
- Outside tests and docs, `git diff 6848cf57c5 HEAD` touches only the two hooked files (9 lines added, 2 removed).

## Scope

The reviewer traced how a dose with insulin and carbs becomes rows in the app's database, how those rows become Nightscout documents, and how documents come back. Before and after, these hold:

- no insulin is counted twice or lost;
- no carbs are duplicated;
- an entry without carbs is unchanged;
- the bolus delivery paths are unchanged;
- sync ids and Nightscout ids stay stable;
- the loop sees the same IOB and COB.

The Nightscout side was read in the 15.0.9 source (`package.json` 15.0.9 of `nightscout/cgm-remote-monitor`):

- `lib/api3/shared/operationTools.js:97-126`
- `lib/api3/generic/create/operation.js`
- `lib/api3/generic/setup.js` (treatments `dedupFallbackFields: ['created_at','eventType']`)
- `lib/api3/storage/mongoCollection/utils.js:171-206`
- `lib/api3/generic/update/validate.js`
- `lib/api3/generic/patch/operation.js` and `patch/validate.js`
- `lib/treatmentDuration.js`

## The three facts of round 6, re-checked on this tip

1. Upload labels. `BS.toNSBolus()` uploads a non-SMB bolus as "Meal Bolus" and an SMB as "Correction Bolus" (`BolusExtension.kt:36`). Upstream uploaded carbs of 12 g and more as "Meal Bolus". Confirmed.
2. How Nightscout matches a POST. AAPS posts with no identifier and no device. Nightscout sets `identifier = uuidv5(device + '_' + date + '_' + eventType)`. If a document with that identifier exists, or one with the same created_at and eventType, the POST replaces it (`replace(..., {isDeduplication: true})`, answer 200). Confirmed. Both keys contain the eventType, so after this change a carbs document can never match a bolus document.
3. Two clock reads in one millisecond.
   - Record-only: the carbs time is read at `MasterActionExecutorImpl.kt:689`, the bolus time when `DetailedBolusInfo` is built in `deliver()` (:1484-1493). Both stamps usually land in one millisecond. Confirmed.
   - A DASH pump bolus is synced at the pod history `createdAt` (`OmnipodDashPumpPlugin.kt:896-897`; `DashHistory.kt:83` `currentTimeMillis()`). That comes after the queue and the BLE command, so it is never the carbs millisecond in practice.

## Scenarios: database rows and Nightscout documents, before and after

The rows in the app's database are the same before and after in every scenario. No file that writes them is changed.

| # | Entry | Rows in the app (unchanged) | Nightscout before | Nightscout after |
|---|---|---|---|---|
| 1 | DASH pump bolus with carbs (phone wizard, treatment dialog, watch, Home Assistant meal via `wizard_prepare`) | BS at the pod command time with pumpId, OMNIPOD_DASH and serial (PumpSync); CA at confirm time, stored by the queue after the bolus succeeds (`CommandQueueImplementation.kt:721-726`) | 2 documents | 2 documents. The bolus document is identical; the carbs label is "Carb Correction" from 12 g |
| 2 | Record-only insulin with carbs (pen dose; treatment dialog forced record-only; wizard forced record-only `BolusWizard.kt:575-595`; remote batch recordOnly with time 0) | BS at the DetailedBolusInfo time (pumpId = that time); CA at "now", usually the same millisecond | 12 g or more in the same millisecond: **1 document, the carbs; the insulin is missing** for Nightscout readers | **2 documents** (the fixed case) |
| 3 | Back-dated record-only (insulin dialog `eventTime`; remote batch with a timestamp) | The insulin dialog sends carbs 0. A remote batch puts the bolus at its timestamp and the carbs at now plus the offset | insulin only; or 2 documents at different times | same; only the carbs label changes |
| 4 | SMB | BS of type SMB, no carbs | "Correction Bolus" | identical |
| 5 | Insulin only (insulin dialog, widget, SMS, watch) | BS | "Meal Bolus" | identical: `toNSCarbs` is never called |
| 6 | Carbs below 12 g, or a negative COB removal | CA | "Carb Correction" | identical, byte for byte |
| 7 | Carbs of 12 g or more, alone or as eCarbs | CA | "Meal Bolus" | "Carb Correction". Amount, date, duration, notes and pump ids are unchanged |
| 8 | Meal carbs plus eCarbs in one millisecond | 2 CA | 1 document if both are in the same size class | always 1 document (R8-3) |
| 9 | Update or delete of an uploaded record | history row → `nsUpdate` | carbs PATCH states the eventType (400 when the label differs); DELETE | carbs PATCH without eventType (200); DELETE unchanged; bolus PATCH unchanged |

**Import from Nightscout into the app (code unchanged).**

- `RemoteTreatment.toTreatment()` decides by content: insulin > 0 makes a bolus, otherwise carbs ≠ 0 makes carbs (`TreatmentMapper.kt:36-80`). It does not look at the eventType.
- `SyncNsBolusTransaction` and `SyncNsCarbsTransaction` match in this order: nsId, then pumpId, pumpType and serial, then the timestamp of a row that has no nsId yet.
- The master imports treatments only with NsClientAcceptInsulin or NsClientAcceptCarbs, or with a full sync (`NsIncomingDataProcessor.kt:182,186`). Both default to false and to false in hardened mode.
- This review assumes import off (`ns_receive_insulin` and `ns_receive_carbs` false), the default. Check it on the phone (Settings → NSClient).

**IOB and COB.**

- On a master phone, the loop's IOB and COB come from its own database. That database is written by the unchanged delivery and record paths. So both are the same before and after.
- The only database write this change touches is the nsId string that Nightscout sends back for a new carbs document. That string is not a loop input.
- Anything that reads treatments from Nightscout (followers, an AAPSClient, Nightscout's own IOB, What-If M2) now also sees the insulin of case 2 (the fixed case). Carbs are unchanged except in R8-2 and R8-3.

**Ids.**

- Local ids, pump ids and endId are untouched.
- Nightscout identifiers already stored are not changed. A record that has an nsId is never posted again (`DataSyncSelectorV3.kt:238-257`).
- A new carbs document of 12 g or more gets another identifier, because its label differs. The identifier is still deterministic and is stored as before (`NSClientV3Plugin.kt:1100-1103`).

## Findings

- **R8-1, confirmed: Nightscout upload only.** No dose, pump command, limit, SMB or AutoISF path and no write to the app's database changes. With import off, the loop sees the same IOB and COB.
- **R8-2, low, new with this fix, install moment only.**
  - The trigger: carbs of 12 g or more that the old build posted as "Meal Bolus". The r16 install kills the app after Nightscout's 201 and before the upload pointer is written (`DataSyncSelectorV3.kt:251-260`; nsIds are written at :124). The new build then posts them again as "Carb Correction". Nightscout keeps both documents.
  - The phone's database is not affected.
  - An importer inserts a second carbs row (`SyncNsCarbsTransaction.kt:58-67`: the timestamp match only takes a row without an nsId), so COB doubles there. Importers are an AAPSClient, a master with NsClientAcceptCarbs on, or a manual full sync. Nightscout COB and What-If count the carbs twice too.
  - The window is under a second.
  - DOSING_REVIEW_R6 named the extra Nightscout document, not the duplicate row an importer would insert.
  - Mitigation, part of the r16 install step: the NSClient upload queue shows 0, no carbs were entered in the last minutes, and no NSClient full sync is run on the master.
- **R8-3, low, accepted.**
  - Two carbs records in one millisecond now always share the label, and Nightscout keeps one. On an importer, deleting one of them can also invalidate the other: `getByNSId` has no order (`CarbsDao.kt:27`).
  - This loses carbs in Nightscout only, never insulin, and never in the master's database while import is off.
  - A setup without QuickWizard eCarbs and without an automation that sends eCarbs has no source for it.
- **R8-4, documentation.**
  - The Home Assistant meal path (`wizard_prepare` → `executeWizardBolus` → DASH) was not affected.
  - Only record-only doses with carbs were affected (case 2).
  - Correct the wording of the planning notes (not in this repo), which described the affected paths too broadly.
- **R8-5, pre-existing collisions from older builds.**
  - Each is one Nightscout identifier shared by a bolus row and a carbs row; the Nightscout document holds the carbs.
  - With import off, editing or deleting them changes Nightscout only. A delete of the bolus also deletes the carbs document there.
  - No repair is needed. The phone's database is correct.
- **R8-6, nit.** The real-clock case in `KusiRecordOnlyCarbsNsTest` catches a revert only when its two clock reads land in one millisecond. The deterministic guards are test 1 of that class and `KusiBolusCarbsNsCollisionTest` ("no carbs amount …"). No change needed.

**Fixes after the review.** None were needed in code: the review has no veto, blocker or major finding. R8-2 is handled
by the install step (verdict, condition 1). R8-4 is a wording fix in planning notes outside this
repo (condition 2). R8-3, R8-5 and R8-6 are accepted as they are. This file was the stub of the port and
now holds the review.

## Answers to the seven scope items

1. **The three facts.** All three re-checked and confirmed, on this tip and in the 15.0.9 source (section above).
2. **The PATCH without eventType.**
   - Nightscout lists `eventType` among the immutable fields (`update/validate.js`) but compares only the fields that are sent. A PATCH without it is accepted, and `validateCommon` with isPatching skips a missing date, utcOffset or app.
   - A deleted document answers 410 before validation, the same as before this change.
   - `nsSdkJson` has `explicitNulls = false` (`NsSdkJson.kt:57`), so the field is left out of the body. `KusiCarbsUpdateEventTypeTest` checks this.
   - On a 400, `NSClientV3Plugin.kt:1079` logs it, `:1150-1151` returns true, and `DataSyncSelectorV3.kt:260` moves the pointer on. There is no retry loop and the queue is not blocked.
   - Nothing else in the update needs the eventType: `normalizeTreatmentDuration` does not read it.
   - Carbs that 3.4 or an older 4.x build stored as "Meal Bolus" stay updatable. Deletes are unchanged (DELETE by identifier).
3. **Entry paths.**
   - Affected on DASH: record-only with carbs (treatment dialog, wizard, a remote batch with recordOnly).
   - Not affected in practice: a normal DASH bolus, the watch, the widget, SMS and Home Assistant (recordOnly false; the bolus is stamped at the pod time).
   - The pen dose of the insulin flow is record-only with typed carbs, so this fix has to ship no later than the flow.
     *Note from round 9 (r16, R9-5):* in the flow as merged, the pen batch always has carbs 0 (`CalmBatchActions.kt:35`);
     carbs go through the stock carbs dialog as their own entry. The fix ships with the flow in r16 anyway.
4. **Collisions from older builds.** See R8-5: no repair. Keep import off and check it on the phone (Settings → NSClient → receive insulin/carbs off).
5. **Two carbs records in one millisecond.** Still acceptable (R8-3).
6. **Readers of Nightscout.**
   - AAPS imports by content, not by label.
   - What-If counts manual boluses by "Meal Bolus" or "Correction Bolus" with insulin > 0. The bolus label is unchanged, and What-If reads carbs from the `carbs` field.
   - The Home Assistant meal path does not filter by eventType.
   - Nightscout's COB and IOB read `carbs` and `insulin`.
7. **Tests and the on-device check.** Tests: see below. After the install, look read-only in Nightscout at the next record-only dose with carbs, or the next meal bolus: there should be two documents. Add no test treatments.

## Tests

Run through `gradle-locked.sh` with `--console=plain --no-daemon --continue -I kusi/ci-known-failures.init.gradle`
and `--rerun` on each task, on 3aaa2b9c62 with a clean tree.

By the reviewer (30 Nov 2026):

| Task | Tests | Failed | Includes |
|---|---:|---:|---|
| `:core:nssdk:jvmTest` | 235 | 0 | `KusiCarbsUpdateEventTypeTest` 4/4 |
| `:plugins:sync:testAndroidHostTest` | 1306 | 0 | `KusiBolusCarbsNsCollisionTest` 5/5, `KusiRecordOnlyCarbsNsTest` 4/4, `CarbsExtensionKtTest`, `LoadTreatmentsWorkerTest` 14/14 |

BUILD SUCCESSFUL.

After the review, with the full `:app` suite as in CI (shard app-wear), 30 Nov 2026 19:01:

| Task | Tests | Failed |
|---|---:|---:|
| `:core:nssdk:jvmTest` | 235 | 0 |
| `:plugins:sync:testAndroidHostTest` | 1306 | 0 |
| `:app:testFullDebugUnitTest` | 222 | 0 |

BUILD SUCCESSFUL. The port's own run had the same counts.

## Verdict

**Ship in r16. No veto. Install only with the owner's go.**

- The change only changes what goes up to Nightscout. No dose, pump command or limit changes, and no row in the app's database.
- With import off, the loop's IOB and COB are the same.
- A record-only dose with carbs keeps its insulin document in Nightscout.

Conditions:

1. Install r16 with the NSClient upload queue at 0 and no carbs entered in the last minutes (R8-2), at a quiet moment
   as always, and only after the owner's go.
2. Correct the R8-4 wording in the planning notes (not in this repo).
3. Ship no later than the insulin flow's pen dose. *Round 9:* met, both are in r16 (and the flow's pen dose
   carries no carbs, see entry paths above).

**Revert.** As in round 6: restore `if (amount < 12) EventType.CARBS_CORRECTION else EventType.MEAL_BOLUS` in `CarbsExtension.kt`. The `updateTreatment` hook can stay or go with it.
