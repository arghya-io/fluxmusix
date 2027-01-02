package com.fluxmusic.app.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Clean makeup-gain sound booster (0..+10 dB) with linked peak limiter and soft-knee
 * saturation so loudness increases without harsh digital clipping.
 */
@OptIn(UnstableApi::class)
class SoundBoostAudioProcessor : BaseAudioProcessor() {

    @Volatile private var enabled = false
    @Volatile private var boostPercent = 0f // 0..100 -> 0..+10 dB

    private var sampleRate = 44_100
    private var smoothedGain = 1f
    private var limiterGain = 1f
    private var gainCoeff = 0f
    private var limiterRelease = 0f

    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }

    fun setBoostPercent(percent: Float) {
        if (!percent.isNaN()) {
            boostPercent = percent.coerceIn(0f, 100f)
        }
    }

    fun getBoostDb(): Float = if (!enabled) 0f else (boostPercent / 100f) * MAX_BOOST_DB

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.channelCount == 2 &&
            inputAudioFormat.sampleRate > 0
        return if (supported) inputAudioFormat else AudioFormat.NOT_SET
    }

    override fun isActive(): Boolean = super.isActive() && enabled && boostPercent > 0.1f

    override fun queueInput(inputBuffer: ByteBuffer) {
        val byteCount = inputBuffer.remaining()
        if (byteCount == 0) return
        val output = replaceOutputBuffer(byteCount)

        val targetGain = if (enabled && boostPercent > 0.1f) {
            val db = (boostPercent / 100f) * MAX_BOOST_DB
            10f.pow(db / 20f)
        } else {
            1f
        }

        if (targetGain <= 1.001f && abs(smoothedGain - 1f) < 0.001f) {
            smoothedGain = 1f
            limiterGain = 1f
            output.put(inputBuffer)
            output.flip()
            return
        }

        val frames = byteCount / 4
        repeat(frames) {
            val rawLeft = inputBuffer.getShort().toFloat()
            val rawRight = inputBuffer.getShort().toFloat()

            smoothedGain += (targetGain - smoothedGain) * gainCoeff
            var left = rawLeft * smoothedGain
            var right = rawRight * smoothedGain

            // Soft-knee saturation above KNEE prevents brittle clipping on peaks
            left = softLimit(left)
            right = softLimit(right)

            // Linked peak limiter keeps stereo image intact
            val peak = max(abs(left), abs(right))
            limiterGain += (1f - limiterGain) * limiterRelease
            if (peak * limiterGain > CEILING) {
                limiterGain = min(limiterGain, CEILING / peak)
            }

            output.putShort(toShort(left * limiterGain))
            output.putShort(toShort(right * limiterGain))
        }
        if (inputBuffer.hasRemaining()) output.put(inputBuffer)
        output.flip()
    }

    private fun softLimit(sample: Float): Float {
        val a = abs(sample)
        if (a <= KNEE) return sample
        val sign = if (sample >= 0f) 1f else -1f
        val excess = (a - KNEE) / (HEADROOM)
        return sign * (KNEE + HEADROOM * tanh(excess.toDouble()).toFloat())
    }

    override fun onFlush() {
        if (inputAudioFormat.sampleRate > 0) sampleRate = inputAudioFormat.sampleRate
        resetState()
    }

    override fun onReset() {
        sampleRate = 44_100
        resetState()
    }

    private fun resetState() {
        gainCoeff = (1.0 - exp(-1.0 / (sampleRate * 0.015))).toFloat()
        limiterRelease = (1.0 - exp(-1.0 / (sampleRate * 0.120))).toFloat()
        smoothedGain = 1f
        limiterGain = 1f
    }

    private fun toShort(sample: Float): Short =
        sample.roundToInt().coerceIn(-32768, 32767).toShort()

    private companion object {
        const val MAX_BOOST_DB = 10f
        const val KNEE = 26_000f
        const val CEILING = 32_500f
        const val HEADROOM = CEILING - KNEE
    }
}
