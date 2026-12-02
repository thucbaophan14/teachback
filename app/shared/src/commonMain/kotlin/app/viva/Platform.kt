package app.viva

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform