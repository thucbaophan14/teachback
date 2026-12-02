package app.viva.ui.common

import app.viva.api.VivaApiException

/** Readable text for an error shown on screen. API errors already carry one. */
fun Throwable.toUserMessage(): String = when (this) {
    is VivaApiException, is IllegalStateException -> message.orEmpty()
    else -> "Something went wrong: ${message ?: this::class.simpleName}"
}
