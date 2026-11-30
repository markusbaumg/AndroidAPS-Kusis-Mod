package app.aaps.kusi.whatif.cli

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

/** Hand-rolled argument parser (no new dependency): `<command> [positionals] [--flag] [--option value | --option=value]`. */
class Args(argv: List<String>) {

    val command: String?
    val positionals = ArrayList<String>()
    private val options = HashMap<String, String>()
    private val flags = HashSet<String>()

    init {
        var i = 0
        var cmd: String? = null
        while (i < argv.size) {
            val a = argv[i]
            when {
                a.startsWith("--") && a.contains('=') -> options[a.substring(2).substringBefore('=')] = a.substringAfter('=')
                a.startsWith("--") && a.substring(2) in FLAGS -> flags += a.substring(2)
                a.startsWith("--") && a.substring(2) in OPTIONS -> {
                    val v = argv.getOrNull(i + 1) ?: throw CliExit(ExitCode.USAGE, "$a needs a value")
                    options[a.substring(2)] = v
                    i++
                }

                a.startsWith("--") -> throw CliExit(ExitCode.USAGE, "unknown option $a")
                cmd == null -> cmd = a
                else -> positionals += a
            }
            i++
        }
        command = cmd
        options.keys.firstOrNull { it !in OPTIONS }?.let { throw CliExit(ExitCode.USAGE, "unknown option --$it") }
    }

    fun flag(name: String) = name in flags
    fun option(name: String): String? = options[name]

    fun int(name: String): Int? = options[name]?.let { it.toIntOrNull() ?: throw CliExit(ExitCode.USAGE, "--$name takes a whole number") }

    /** Local date (inclusive) at the start of the day, in the tool's zone. */
    fun dayStart(name: String, zone: ZoneId): Long? = date(name)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()

    /** Local date (inclusive) at the end of the day. */
    fun dayEnd(name: String, zone: ZoneId): Long? = date(name)?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()?.minus(1)

    private fun date(name: String): LocalDate? = options[name]?.let {
        try {
            LocalDate.parse(it)
        } catch (_: DateTimeParseException) {
            throw CliExit(ExitCode.USAGE, "--$name takes a date YYYY-MM-DD")
        }
    }

    companion object {

        val FLAGS = setOf("allow-dirty", "oracle", "force", "json", "help")
        val OPTIONS = setOf("home", "out", "tz", "threads", "csv-sep", "from", "to", "limit", "variants")

        /** The zone to set before any AAPS class loads (Main). */
        fun zoneOf(argv: Array<String>, env: Map<String, String> = System.getenv()): String {
            val i = argv.indexOf("--tz")
            return argv.firstOrNull { it.startsWith("--tz=") }?.substringAfter('=')
                ?: argv.getOrNull(i + 1)?.takeIf { i >= 0 }
                ?: env["WHATIF_TZ"]?.takeIf { it.isNotBlank() }
                ?: DEFAULT_ZONE
        }

        const val DEFAULT_ZONE = "Europe/Zurich"
    }
}
