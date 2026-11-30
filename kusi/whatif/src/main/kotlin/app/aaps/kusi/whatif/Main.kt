package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.cli.Args
import app.aaps.kusi.whatif.cli.Cli
import java.util.Locale
import java.util.TimeZone
import kotlin.system.exitProcess

/**
 * Sets the phone's zone and locale first (DESIGN 4.5): determine_basal (skip_neutral_temps, minute of the hour)
 * and the plugin (activity hour) read the system zone, and number texts follow the locale. Nothing of AAPS is
 * loaded before these two lines.
 */
fun main(argv: Array<String>) {
    val zone = Args.zoneOf(argv)
    val tz = TimeZone.getTimeZone(zone)
    if (tz.id != zone) {
        System.err.println("whatif: unknown time zone '$zone'")
        exitProcess(2)
    }
    TimeZone.setDefault(tz)
    Locale.setDefault(Locale.US)
    exitProcess(Cli.run(argv, zone = tz.toZoneId()))
}
