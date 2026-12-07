package app.viva.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioRecord
import android.media.MediaRecorder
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
import android.media.AudioFormat as AndroidAudioFormat

/**
 * Records the microphone with [AudioRecord] straight into a WAV file, 16 kHz mono 16-bit (SPEC 3.2).
 * The header is rewritten with the final size on stop.
 */
class AndroidAudioRecorder(private val context: Context) : AudioRecorder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val level = MutableStateFlow(0f)
    private var session: Session? = null

    override val levels: Flow<Float> = level

    override suspend fun start(outputPath: String) {
        cancel()
        val record = openRecord()
        val file = RandomAccessFile(outputPath, "rw").apply {
            setLength(0)
            write(wavHeader(0))
        }
        record.startRecording()
        if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            record.release()
            file.close()
            File(outputPath).delete()
            error("The microphone is busy. Close other apps that record and try again.")
        }
        session = Session(outputPath, record, file, scope.launch { copy(record, file) })
    }

    override suspend fun stop(): Recording {
        val active = checkNotNull(session) { "Recording has not started." }
        session = null
        active.record.stop()
        active.reader.join()
        active.record.release()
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
        active.record.stop()
        active.record.release()
        active.file.close()
        File(active.path).delete()
        level.value = 0f
    }

    private fun openRecord(): AudioRecord {
        val allowed = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        check(allowed) { "TeachBack needs microphone access to record. Allow it in Settings and try again." }
        val minBuffer = AudioRecord.getMinBufferSize(AudioFormat.SAMPLE_RATE, CHANNEL, ENCODING)
        check(minBuffer > 0) { "This device cannot record 16 kHz mono audio." }
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            AudioFormat.SAMPLE_RATE,
            CHANNEL,
            ENCODING,
            maxOf(minBuffer, AudioFormat.BYTES_PER_SECOND / READS_PER_SECOND) * 2,
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            error("No microphone is available. Check the input device and try again.")
        }
        return record
    }

    /** Copies microphone data to the file until recording stops, updating the level meter. */
    private fun CoroutineScope.copy(record: AudioRecord, file: RandomAccessFile) {
        val buffer = ByteArray(AudioFormat.BYTES_PER_SECOND / READS_PER_SECOND)
        while (isActive) {
            val read = record.read(buffer, 0, buffer.size)
            if (read <= 0) break
            file.write(buffer, 0, read)
            level.value = meterLevel(pcm16Decibels(buffer, read))
        }
    }

    private class Session(val path: String, val record: AudioRecord, val file: RandomAccessFile, val reader: Job)

    private companion object {
        const val CHANNEL = AndroidAudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AndroidAudioFormat.ENCODING_PCM_16BIT
        const val WAV_HEADER_BYTES = 44L
        const val MS_PER_SECOND = 1_000L
        const val READS_PER_SECOND = 10
    }
}
