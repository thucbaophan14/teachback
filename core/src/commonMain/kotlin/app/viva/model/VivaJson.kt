package app.viva.model

import kotlinx.serialization.json.Json

/** The JSON configuration used by the apps, the server and the fixtures. */
val VivaJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    prettyPrint = false
}
