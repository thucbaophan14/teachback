@file:OptIn(ExperimentalForeignApi::class)

package app.viva.platform

import app.viva.audio.AudioFormat
import app.viva.audio.meterLevel
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import platform.AVFAudio.AVAudioRecorder
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.Foundation.NSURL

/** `AVAudioRecorder` with Linear PCM, 16 kHz mono 16-bit. The `.wav` extension selects the WAV container. */
class IosAudioRecorder : AudioRecorder {
    private var recorder: AVAudioRecorder? = null

    override val levels: Flow<Float> = flow {
        while (currentCoroutineContext().isActive) {
            emit(currentLevel())
            delay(LEVEL_INTERVAL_MS)
        }
    }

    override suspend fun start(outputPath: String) {
        cancel()
        activateAudioSession()
        val settings = mapOf<Any?, Any?>(
            AVFormatIDKey to kAudioFormatLinearPCM.toInt(),
            AVSampleRateKey to AudioFormat.SAMPLE_RATE.toDouble(),
            AVNumberOfChannelsKey to AudioFormat.CHANNELS,
            AVLinearPCMBitDepthKey to AudioFormat.BITS_PER_SAMPLE,
            AVLinearPCMIsFloatKey to false,
            AVLinearPCMIsBigEndianKey to false,
        )
        val newRecorder = AVAudioRecorder(uRL = NSURL.fileURLWithPath(outputPath), settings = settings, error = null)
        check(newRecorder.prepareToRecord() && newRecorder.record()) { "The microphone could not be started." }
        newRecorder.meteringEnabled = true
        recorder = newRecorder
    }

    override suspend fun stop(): Recording {
        val active = checkNotNull(recorder) { "Recording has not started." }
        val durationMs = (active.currentTime * MS_PER_SECOND).toLong()
        active.stop()
        recorder = null
        return Recording(path = checkNotNull(active.url.path), durationMs = durationMs)
    }

    override fun cancel() {
        val active = recorder ?: return
        recorder = null
        active.stop()
        active.deleteRecording()
    }

    private fun currentLevel(): Float {
        val active = recorder ?: return 0f
        active.updateMeters()
        return meterLevel(active.averagePowerForChannel(0u))
    }

    private companion object {
        const val LEVEL_INTERVAL_MS = 100L
        const val MS_PER_SECOND = 1_000.0
    }
}
