package app.aaps.kusi.whatif.cli

import java.io.PrintStream
import java.time.ZoneId

/** Dispatch (DESIGN 7.1). Returns the exit code; never calls exitProcess itself (tests call it). */
object Cli {

    val USAGE = """
        What-If AutoISF: the phone's own AutoISF code replayed on recorded loops (replay only, no dosing).

        whatif import <export.tar | folder | androidaps.db>   copy + verify + manifest (prints the export id)
        whatif info                                         imported exports, row ranges, builds and eras
        whatif control [--from D] [--to D]                  control gate only -> control.csv + report.html
        whatif check <variants.yaml> [--from D] [--to D]    validate a variants file (E/W codes), also on the loops
        whatif run <variants.yaml> [--from D] [--to D]      gate first, then the variants -> 4 CSV files + report.html
        whatif show <YYYY-MM-DDTHH:MM> [--variants F] [--json]   one loop in detail
        whatif knobs                                        the settings a variant may change (class, key, range)
        whatif golden                                       11 synthetic golden cases (CI smoke)
        whatif selftest [--home DIR]                        synthetic export end to end (CI)
        whatif selfcheck --oracle [--limit N]               route A vs the real invoke() on imported rows
        whatif forget <export-id>                           delete an imported export

        Options: --home DIR (default ${'$'}WHATIF_HOME or ~/.local/share/whatif-autoisf), --out DIR (default <home>/reports/<time>-<cmd>),
                 --tz ZONE (default Europe/Zurich), --threads N, --csv-sep , or ;, --force (variants even after a gate FAIL),
                 --limit N, --allow-dirty (dosing tree changed since the build; development only), --help. Dates are local and inclusive.
        Exit codes: 0 ok / PASS / WARN, 1 unexpected error, 2 usage or variants file error, 3 control gate FAIL, 4 input error.
    """.trimIndent()

    fun run(argv: Array<String>, out: PrintStream = System.out, err: PrintStream = System.err, zone: ZoneId = ZoneId.systemDefault()): Int =
        try {
            val args = Args(argv.toList())
            val c = Commands(args, out, zone, argv.toList())
            // --help anywhere (e.g. `whatif run v.yaml --help`) prints the usage and runs nothing
            val command = if (args.flag("help")) "help" else args.command
            val exit = when (command) {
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
                "check"              -> c.check()
                "run"                -> c.run()
                "show"               -> c.show()
                else                 -> throw CliExit(ExitCode.USAGE, "unknown command '$command'\n\n$USAGE")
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
