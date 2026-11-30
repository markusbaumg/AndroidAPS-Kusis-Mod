package app.aaps.kusi.whatif.cli

/** DESIGN 7.1. */
enum class ExitCode(val code: Int) {
    OK(0),
    UNEXPECTED(1),
    USAGE(2),
    GATE_FAIL(3),
    INPUT(4)
}

/** Ends a command with an exit code and a one-line message (no stack trace). */
class CliExit(val exit: ExitCode, message: String) : Exception(message)
