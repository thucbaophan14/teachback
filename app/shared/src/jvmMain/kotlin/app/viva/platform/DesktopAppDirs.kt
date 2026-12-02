package app.viva.platform

import java.io.File

/** `java.io.tmpdir/viva` (SPEC 3.2). */
class DesktopAppDirs : AppDirs {
    override val cacheDir: String =
        File(System.getProperty("java.io.tmpdir"), "viva").apply { mkdirs() }.absolutePath
}
