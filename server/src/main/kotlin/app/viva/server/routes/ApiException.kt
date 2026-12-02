package app.viva.server.routes

import io.ktor.http.HttpStatusCode

/** An error with a message that can be shown to the user as is. */
class ApiException(val status: HttpStatusCode, override val message: String) : RuntimeException(message)

fun badRequest(message: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, message)

fun notFound(message: String): Nothing = throw ApiException(HttpStatusCode.NotFound, message)

fun unauthorized(message: String): Nothing = throw ApiException(HttpStatusCode.Unauthorized, message)

fun forbidden(message: String): Nothing = throw ApiException(HttpStatusCode.Forbidden, message)
