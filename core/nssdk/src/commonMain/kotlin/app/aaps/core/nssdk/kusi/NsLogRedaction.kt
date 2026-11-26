package app.aaps.core.nssdk.kusi

/**
 * Kusi: keeps Nightscout secrets out of the HTTP log.
 *
 * The HTTP log goes into the AAPS log files, which get shared for support. On 4.x the logger writes
 * one line per request and one per response, each with the full URL. The token refresh call carries
 * the long-lived access token in its path (GET /api/v2/authorization/request/<token>), so every
 * refresh wrote the token to the log, twice. This masks it, and the two other places a token can
 * stand in a logged line: a `token=` / `secret=` query parameter and a `"token":"..."` JSON field
 * (the fresh JWT in the refresh answer; bodies are not logged on 4.x today, kept from the 3.4 fix
 * in case they are again).
 *
 * Log text only; the requests are untouched.
 */
object NsLogRedaction {

    const val REDACTED = "██"

    private val AUTH_REQUEST_PATH = Regex("(/api/v2/authorization/request/)[^\\s?\"]+")
    private val QUERY_SECRET = Regex("([?&](?:token|secret)=)[^&\\s\"]+", RegexOption.IGNORE_CASE)
    private val JSON_TOKEN = Regex("(\"token\"\\s*:\\s*\")[^\"]+\"")

    fun redactSecrets(line: String): String =
        line.replace(AUTH_REQUEST_PATH) { it.groupValues[1] + REDACTED }
            .replace(QUERY_SECRET) { it.groupValues[1] + REDACTED }
            .replace(JSON_TOKEN) { it.groupValues[1] + REDACTED + "\"" }

    /** [logger], with every line passed through [redactSecrets] first. */
    fun redacting(logger: (String) -> Unit): (String) -> Unit = { line -> logger(redactSecrets(line)) }
}
