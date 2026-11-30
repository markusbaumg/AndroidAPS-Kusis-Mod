# DOSING review, round 6: track ns-bolus

Carbs are uploaded to Nightscout as "Carb Correction", always. This changes what Nightscout holds as delivered
insulin (a record that was lost is kept). It changes no dose, no pump command and nothing in the app's database.

**What was seen.** Emulator, virtual pump, Nightscout 15.0.9 (API v3): a wizard dose of 1.1 U + 20 g was delivered
and stored in the app, but Nightscout held one treatment for that moment: "Meal Bolus", 20 g, no insulin, created
and modified 18 ms apart.

**Cause.** Three facts, each read in the source:

1. `BS.toNSBolus()` uploads every bolus that is not an SMB as "Meal Bolus". `CA.toNSCarbs()` uploaded carbs below
   12 g as "Carb Correction" and from 12 g as "Meal Bolus". Same rule in 3.4, in tag 4.0.0 and in nightscout/dev.
2. AAPS posts a new treatment without identifier and without device. Nightscout then derives the identifier from
   device, date and eventType (`lib/api3/shared/operationTools.js`, `calculateIdentifier`), and a POST whose
   identifier exists is a replacement of that document (`lib/api3/generic/create/operation.js`, answer 200,
   `isDeduplication`). Read in the 15.0.9 source of the test server.
3. A bolus and its carbs usually carry the same millisecond when both are stamped from one `DetailedBolusInfo`:
   the pump driver records the bolus at `detailedBolusInfo.timestamp` (virtual pump), or the dose is only recorded
   (record-only). These are two clock reads a few lines apart (`DetailedBolusInfo.timestamp` at construction, the
   carbs time by `dateUtil.now()` in the `apply` block), on every entry path of `MasterActionExecutorImpl`: the
   same millisecond is the usual result, not a guaranteed one. The 3.4 wizard stamped the carbs when the
   confirmation opened, seconds earlier.

   Not read from the emulator: that the two records of the observed dose had the same millisecond. It is inferred
   from the single Nightscout document (created and modified 18 ms apart) and rule 2.

Same date and same eventType: one document. Whichever is uploaded second wins. An earlier dose of 0.3 U + 5 g
kept both records because 5 g is below 12 g.

**Who is affected.**

| Entry path | Bolus time | Carbs time | Collides (carbs >= 12 g, carb time 0) |
|---|---|---|---|
| Wizard, QuickWizard, watch wizard, widget wizard, remote wizard commit: virtual pump | `DetailedBolusInfo.timestamp` | clock read next to it | yes, nearly always |
| Treatment dialog, remote batch (insulin + carbs): virtual pump | same | same | yes, nearly always |
| The same paths with Omnipod DASH | `createdAt` of the pod command, written by the driver later | at confirmation | only if both land on the same millisecond: not seen, not excluded |
| Record-only with insulin and carbs (pump not initialised, no bolus allowed): any pump | `DetailedBolusInfo.timestamp` | clock read next to it | yes, nearly always |
| Bolus only, carbs only | | | no |
| Carbs below 12 g, or carb time not 0 | | | no |

So it is not limited to the remote path. On the owner's phone (DASH) a normal dose is not affected in practice;
a dose that is only recorded together with carbs (for example a pen injection while no pod is active) is.

**Change.**

- `CarbsExtension.kt`: carbs eventType is `CARBS_CORRECTION` for every amount. No bolus eventType is ever used by
  a carbs document, so a carbs upload cannot replace an insulin document, and the reverse.
- `NSAndroidClientImpl.updateTreatment`: a carbs PATCH does not state the eventType. Nightscout refuses a PATCH
  that states another eventType than the stored one (`update/validate.js`, 400), and `NSClientV3Plugin` moves past a
  400. Carbs uploaded by 3.4 are stored as "Meal Bolus"; without this their later edits would not reach Nightscout.
  Upstream leaves `date` and `utcOffset` out of the same request for the same reason.

**Not changed.** Bolus upload (eventType, amount, time). Carbs amount, time, duration. The app's database. The
import: `RemoteTreatment.toTreatment()` decides by content (insulin > 0: bolus; else carbs != 0: carbs), not by
eventType, and matches by Nightscout identifier, so records already uploaded are neither duplicated nor uploaded
again. The xDrip broadcast (`xdrip/extensions/CarbsExtension.kt`) keeps the upstream rule.

**Effect in Nightscout.** Carbs of 12 g and more entered from now on are listed as "Carb Correction" instead of
"Meal Bolus". Assumed, not tested: Nightscout's COB, reports and other followers read the `carbs` field and do not
depend on that label.

**Left as it is.**

- A Nightscout document that holds insulin and carbs together (entered in Nightscout's careportal) is imported as
  the bolus only. Upstream behaviour, same in 3.4, not touched.
- Two carbs records at the same millisecond now always share the eventType (before: only if both were below
  12 g or both 12 g and more), and Nightscout then keeps one of them. This is plausible, not rare, for a dose with
  meal carbs and eCarbs where the eCarbs delay is 0 and the carb time is 0: both times are read in the same call
  (`MasterActionExecutorImpl`: wizard and QuickWizard `eventTime = currentTime` and then
  `carbsTimestamp = dateUtil.now()` in `executeWizardBolus`; fixed dose and remote batch `carbsTime` and
  `eCarbsTime`). With a delay or a carb time other than 0 the two times differ by minutes. It loses carbs in
  Nightscout, never insulin; the app's own COB is not affected. Derived from the code, not run. If a QuickWizard
  with eCarbs and delay 0 is in use, test that one dose against the test Nightscout.
- Carbs of 12 g and more that 3.4 posted as "Meal Bolus" and whose Nightscout identifier did not come back to the
  phone before the switch (upload in flight, acknowledgement lost) are posted again by 4.x as "Carb Correction".
  Nightscout derives another identifier and stores a second carbs document. Carbs only, narrow window. Avoided by
  checking before the install that the NSClient tab of 3.4 shows an empty upload queue. Derived from rule 2, not run.
- Records that collided before this fix carry one Nightscout identifier in two local records. None existed on a
  phone that had not yet uploaded with 4.x; the test emulator had them.

**Tests.** `KusiBolusCarbsNsCollisionTest` (2 of 5 fail before the change), `KusiCarbsUpdateEventTypeTest` (1 of 4
fails before). `:core:nssdk:jvmTest` 235 and `:plugins:sync:testAndroidHostTest` 1299 pass.

The collision is reproduced at mapper level: the test models Nightscout's identifier as date + eventType. It does
not see a change of Nightscout's rule or a collision made elsewhere. Not tested: an upload against a Nightscout
server with this change. Open at the time of this review (the 4.x port is reviewed in DOSING_REVIEW_R8_ns_carbs.md), on the test emulator against the test Nightscout: one wizard
dose of 12 g or more (expected: two documents, insulin as "Meal Bolus", carbs as "Carb Correction"), and one edit
of a carbs record that is stored as "Meal Bolus".

**Revert.** Restore `if (amount < 12) EventType.CARBS_CORRECTION else EventType.MEAL_BOLUS` in `CarbsExtension.kt`.
