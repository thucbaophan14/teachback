package app.viva.data

import app.viva.platform.AppDirs
import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readByteArray

/** Recording files in the platform cache folder, read and written with kotlinx-io from common code. */
class RecordingFiles(dirs: AppDirs) {
    private val folder = Path(dirs.cacheDir, FOLDER)

    /** Where the recording in progress is written. There is only ever one. */
    val currentRecordingPath: String get() = path(CURRENT_RECORDING)

    /** Where the audio of an uploaded attempt is kept for evidence playback. */
    fun attemptAudioPath(attemptId: String): String = path("attempt-$attemptId.wav")

    fun followUpAudioPath(attemptId: String): String = path("attempt-$attemptId-follow-up.wav")

    fun exists(path: String): Boolean = SystemFileSystem.exists(Path(path))

    fun read(path: String): ByteArray = SystemFileSystem.source(Path(path)).buffered().use { it.readByteArray() }

    /** Size in bytes, or `null` when the file does not exist yet. */
    fun size(path: String): Long? = SystemFileSystem.metadataOrNull(Path(path))?.size

    /** Up to [length] bytes starting at [offset], read from a file that may still be growing. */
    fun read(path: String, offset: Long, length: Long): ByteArray =
        SystemFileSystem.source(Path(path)).buffered().use { source ->
            source.skip(offset)
            val bytes = Buffer()
            var done = false
            while (!done && bytes.size < length) {
                done = source.readAtMostTo(bytes, length - bytes.size) == -1L
            }
            bytes.readByteArray()
        }

    fun write(path: String, bytes: ByteArray) {
        SystemFileSystem.sink(Path(path)).buffered().use { it.write(bytes) }
    }

    fun move(from: String, to: String) = SystemFileSystem.atomicMove(Path(from), Path(to))

    /** Deletes every recording kept on this device. */
    fun deleteAll() {
        if (!SystemFileSystem.exists(folder)) return
        SystemFileSystem.list(folder).forEach(SystemFileSystem::delete)
    }

    private fun path(name: String): String {
        SystemFileSystem.createDirectories(folder)
        return Path(folder, name).toString()
    }

    private companion object {
        const val FOLDER = "recordings"
        const val CURRENT_RECORDING = "current.wav"
    }
}
