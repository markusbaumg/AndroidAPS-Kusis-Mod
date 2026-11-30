package app.aaps.plugins.sync.nsclientV3.extensions

import app.aaps.core.data.model.CA
import app.aaps.core.data.model.IDs
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.data.time.T
import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.core.nssdk.localmodel.treatment.EventType
import app.aaps.core.nssdk.localmodel.treatment.NSCarbs
import kotlin.math.min

fun NSCarbs.toCarbs(): CA =
    CA(
        isValid = isValid,
        timestamp = date ?: throw IllegalArgumentException(),
        utcOffset = T.mins(utcOffset ?: 0L).msecs(),
        amount = min(carbs, HardLimits.MAX_CARBS.toDouble()),
        notes = notes,
        duration = min(duration ?: 0L, T.hours(HardLimits.MAX_CARBS_DURATION_HOURS).msecs()),
        ids = IDs(nightscoutId = identifier, pumpId = pumpId, pumpType = PumpType.fromString(pumpType), pumpSerial = pumpSerial, endId = endId)
    )

fun CA.toNSCarbs(): NSCarbs =
    NSCarbs(
        // KUSI: ns-bolus - upstream: `if (amount < 12) CARBS_CORRECTION else MEAL_BOLUS`. A bolus is "Meal Bolus"
        // too, and Nightscout v3 takes two documents with the same date and eventType for one: carbs stamped
        // at the millisecond of their bolus replaced the insulin document. Carbs never share a bolus eventType.
        eventType = EventType.CARBS_CORRECTION,
        isValid = isValid,
        date = timestamp,
        utcOffset = T.msecs(utcOffset).mins(),
        carbs = amount,
        notes = notes,
        duration = if (duration != 0L) duration else null,
        identifier = ids.nightscoutId,
        pumpId = ids.pumpId,
        pumpType = ids.pumpType?.name,
        pumpSerial = ids.pumpSerial,
        endId = ids.endId
    )
