package app.viva.platform

import app.viva.audio.AudioFormat
import app.viva.audio.meterLevel
import app.viva.audio.pcm16Decibels
import app.viva.audio.wavHeader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.RandomAccessFile
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.TargetDataLine
import javax.sound.sampled.AudioFormat as JavaAudioFormat

/**
 * Records the default microphone with a `TargetDataLine` straight into a WAV file,
 * 16 kHz mono 16-bit (SPEC 3.2). The header is rewritten with the final size on stop.
 */
class DesktopAudioRecorder : AudioRecorder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val level = MutableStateFlow(0f)
    private var session: Session? = null

    override val levels: Flow<Float> = level

    override suspend fun start(outputPath: String) {
        cancel()
        val format = JavaAudioFormat(
            AudioFormat.SAMPLE_RATE.toFloat(),
            AudioFormat.BITS_PER_SAMPLE,
            AudioFormat.CHANNELS,
            true,
            false,
        )
        val line = try {
            AudioSystem.getTargetDataLine(format).apply {
                open(format)
                start()
            }
        } catch (e: LineUnavailableException) {
            throw IllegalStateException("No microphone is available. Check the input device and try again.", e)
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("This microphone cannot record 16 kHz mono audio.", e)
        }
        val file = RandomAccessFile(outputPath, "rw").apply {
            setLength(0)
            write(wavHeader(0))
        }
        session = Session(outputPath, line, file, scope.launch { copy(line, file) })
    }

    override suspend fun stop(): Recording {
        val active = checkNotNull(session) { "Recording has not started." }
        session = null
        active.line.stop()
        active.line.close()
        active.reader.join()
        val dataBytes = active.file.length() - WAV_HEADER_BYTES
        active.file.seek(0)
        active.file.write(wavHeader(dataBytes))
        active.file.close()
        level.value = 0f
        return Recording(active.path, durationMs = dataBytes * MS_PER_SECOND / AudioFormat.BYTES_PER_SECOND)
    }

    override fun cancel() {
        val active = session ?: return
        session = null
        active.reader.cancel()
        active.line.stop()
        active.line.close()
        active.file.close()
        File(active.path).delete()
        level.value = 0f
    }

    /** Copies microphone data to the file until the line is closed, updating the level meter. */
    private fun CoroutineScope.copy(line: TargetDataLine, file: RandomAccessFile) {
        val buffer = ByteArray(AudioFormat.BYTES_PER_SECOND / READS_PER_SECOND)
        while (isActive) {
            val read = line.read(buffer, 0, buffer.size)
            if (read <= 0) break
            file.write(buffer, 0, read)
            level.value = meterLevel(pcm16Decibels(buffer, read))
        }
    }

    private class Session(val path: String, val line: TargetDataLine, val file: RandomAccessFile, val reader: Job)

    private companion object {
        const val WAV_HEADER_BYTES = 44L
        const val MS_PER_SECOND = 1_000L
        const val READS_PER_SECOND = 10
    }
}
