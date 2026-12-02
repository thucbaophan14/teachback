package app.viva.server.ai

/** A call to Groq or Gemini failed or returned something unusable. The message is for the server log. */
class AiProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)
