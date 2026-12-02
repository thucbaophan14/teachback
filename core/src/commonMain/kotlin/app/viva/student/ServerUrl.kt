package app.viva.student

/** The server the app talks to until the user changes it. The iOS simulator reaches the Mac at localhost. */
const val DEFAULT_SERVER_URL = "http://localhost:8080"

/**
 * Cleans up a server address typed by the user: trims it, adds `http://` when no scheme is given,
 * and removes trailing slashes. Returns [DEFAULT_SERVER_URL] for a blank input.
 */
fun normalizeServerUrl(input: String): String {
    val trimmed = input.trim().trimEnd('/')
    return when {
        trimmed.isEmpty() -> DEFAULT_SERVER_URL
        "://" in trimmed -> trimmed
        else -> "http://$trimmed"
    }
}
