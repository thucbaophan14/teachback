package app.viva.student

/** The server the app talks to until the user changes it. The iOS simulator and desktop reach the Mac at localhost. */
const val DEFAULT_SERVER_URL = "http://localhost:8080"

/** The Android emulator reaches the host machine at 10.0.2.2 (SPEC 3.5). */
const val ANDROID_EMULATOR_SERVER_URL = "http://10.0.2.2:8080"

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
