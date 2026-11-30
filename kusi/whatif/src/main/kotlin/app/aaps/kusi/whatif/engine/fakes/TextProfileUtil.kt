package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.format.NumberFormat
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.interfaces.profile.ProfileUtil

/**
 * ProfileUtil for the reason and console texts only (DetermineBasalAutoISF.convert_bg, the plugin's
 * parabola line) and the mmol/L detection of the lgsThreshold setting. Same formatting as
 * ProfileUtilImpl.toUnitsString (NumberFormat.INTEGER / DECIMAL_1 of :core:data); it never changes a
 * number the loop doses with. The units follow the loop's profile (out_units).
 */
class TextProfileUtil(var mmol: Boolean = false) : ProfileUtil by strict<ProfileUtil>() {

    override val units: GlucoseUnit get() = if (mmol) GlucoseUnit.MMOL else GlucoseUnit.MGDL

    override fun fromMgdlToStringInUnits(valueInMgdl: Double?, targetUnits: GlucoseUnit): String =
        valueInMgdl?.let {
            if (targetUnits == GlucoseUnit.MGDL) NumberFormat.INTEGER.format(it)
            else NumberFormat.DECIMAL_1.format(it * Constants.MGDL_TO_MMOLL)
        } ?: ""

    override fun convertToMgdlDetect(anyBg: Double): Double = if (anyBg >= 36) anyBg else anyBg * Constants.MMOLL_TO_MGDL

    fun setUnits(outUnits: String) {
        mmol = outUnits == "mmol/L"
    }
}
