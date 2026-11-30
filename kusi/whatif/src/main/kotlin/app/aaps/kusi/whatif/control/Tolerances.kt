package app.aaps.kusi.whatif.control

/** DESIGN 6.2: the tolerances only absorb JSON rounding; route A reproduces every field bit for bit. */
object Tolerances {

    const val UNITS = 0.0005
    const val RATE = 0.0005
    const val INSULIN_REQ = 0.005
    const val EVENTUAL_BG = 0.5
    const val VARIABLE_SENS = 0.05
    const val SENSITIVITY_RATIO = 0.005
    const val FACTOR = 1e-6
    const val SMB_RATIO_2DP = 1e-9

    /** DESIGN 6.4: per gated column. */
    const val COLUMN_PASS_PERCENT = 99.5
}
