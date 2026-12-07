package app.viva.student

/** The hosted live server the app talks to until the user changes it in Settings, on every platform. */
const val DEFAULT_SERVER_URL = "https://teachback-e6yv.onrender.com"

/**
 * Cleans up a server address typed by the user: trims it, adds `http://` when no scheme is given,
 * and removes trailing slashes. Returns [default] for a blank input.
 */
fun normalizeServerUrl(input: String, default: String = DEFAULT_SERVER_URL): String {
    val trimmed = input.trim().trimEnd('/')
    return when {
        trimmed.isEmpty() -> default
        "://" in trimmed -> trimmed
        else -> "http://$trimmed"
    }
}
