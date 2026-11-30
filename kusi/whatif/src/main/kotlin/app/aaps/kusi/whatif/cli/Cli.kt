package app.aaps.kusi.whatif.cli

import java.io.PrintStream
import java.time.ZoneId

/** Dispatch (DESIGN 7.1). Returns the exit code; never calls exitProcess itself (tests call it). */
object Cli {

    val USAGE = """
        What-If AutoISF: the phone's own AutoISF code replayed on recorded loops (replay only, no dosing).

        whatif import <export.tar | folder | androidaps.db>   copy + verify + manifest (prints the export id)
        whatif info                                         imported exports, builds and eras
        whatif control [--from D] [--to D] [--limit N]      replay every loop unchanged and compare with the phone
        whatif knobs                                        the settings a variant may change (class, key, range)
        whatif golden                                       11 synthetic golden cases (CI smoke)
        whatif selftest [--home DIR]                        synthetic export end to end (CI)
        whatif selfcheck --oracle [--limit N]               route A vs the real invoke() on imported rows
        whatif forget <export-id>                           delete an imported export

        Options: --home DIR (default ${'$'}WHATIF_HOME or ~/.local/share/whatif-autoisf), --tz ZONE (default Europe/Zurich),
                 --allow-dirty (dosing tree changed since the build; development only). Dates are local and inclusive.
        Exit codes: 0 ok, 1 unexpected error, 2 usage, 3 control or check failed, 4 input error.
    """.trimIndent()

    fun run(argv: Array<String>, out: PrintStream = System.out, err: PrintStream = System.err, zone: ZoneId = ZoneId.systemDefault()): Int =
        try {
            val args = Args(argv.toList())
            val c = Commands(args, out, zone)
            val exit = when (args.command) {
                null, "help", "-h"   -> {
                    out.println(USAGE)
                    ExitCode.OK
                }

                "import"             -> c.import()
                "info"               -> c.info()
                "forget"             -> c.forget()
                "control"            -> c.control()
                "knobs"              -> c.knobs()
                "golden"             -> c.golden()
                "selftest"           -> c.selftest()
                "selfcheck"          -> c.selfcheck()
                "check", "run", "show" -> c.notYet(args.command)
                else                 -> throw CliExit(ExitCode.USAGE, "unknown command '${args.command}'\n\n$USAGE")
            }
            exit.code
        } catch (e: CliExit) {
            err.println("whatif: ${e.message}")
            e.exit.code
        } catch (e: Exception) {
            err.println("whatif: unexpected error")
            e.printStackTrace(err)
            ExitCode.UNEXPECTED.code
        }
}
