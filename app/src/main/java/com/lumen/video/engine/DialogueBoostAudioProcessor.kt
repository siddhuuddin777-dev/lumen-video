package com.lumen.video.engine

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Custom PCM AudioProcessor providing:
 * 1. Night Dialogue Boost: soft dynamic-range compression lifting quiet speech while
 *    gently limiting loud explosions (tuned for GOBOULT Z60 Bluetooth earbuds).
 * 2. Software Gain Boost up to 200% (2.0x) for right-side vertical volume gesture.
 */
@UnstableApi
class DialogueBoostAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var dialogueBoostEnabled: Boolean = false

    @Volatile
    var softwareGain: Float = 1.0f // 0.0 .. 2.0 (values > 1.0 amplify in PCM space)

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun isActive(): Boolean {
        return super.isActive() && (dialogueBoostEnabled || softwareGain > 1.01f || softwareGain < 0.99f)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val gain = softwareGain.coerceIn(0f, 2.0f)
        val boost = dialogueBoostEnabled

        while (inputBuffer.remaining() >= 2) {
            val rawSample = inputBuffer.short
            var normalized = rawSample / 32768f

            if (boost) {
                // Soft-knee upward compressor for quiet dialogue + smooth tanh ceiling
                val magnitude = abs(normalized)
                val makeup = if (magnitude < 0.22f) {
                    2.15f - (magnitude / 0.22f) * 0.70f // lift quiet speech ~ +6.6 dB
                } else {
                    1.25f
                }
                normalized = tanh(normalized * makeup * 1.15f)
            }

            if (gain != 1.0f) {
                normalized = if (gain > 1.0f) {
                    // Soft-clipping above 100% avoids harsh crackle on earbuds
                    tanh(normalized * gain)
                } else {
                    (normalized * gain)
                }
            }

            val processed = (normalized * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outputBuffer.putShort(processed)
        }

        // Handle odd trailing byte defensively
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }

        outputBuffer.flip()
    }
}
