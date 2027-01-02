package com.fluxmusic.app.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * "8D" orbit for 16-bit stereo PCM that follows each song's dynamics. Bass stays centred;
 * the rest is panned, with subtle inter-ear delay and shading. Designed for headphones.
 *
 * Controls may be called from any thread. DSP state belongs to the playback thread.
 *
 * Media3 reads [isActive] only when the audio pipeline is flushed. After switching from OFF
 * to another mode, flush the player (e.g. seek to the current position). Switching to OFF
 * fades out immediately, and the processor leaves the pipeline on the next flush.
 */
@OptIn(UnstableApi::class)
class AdaptiveEightDAudioProcessor : BaseAudioProcessor() {

    enum class Mode { OFF, AUTO_ADAPTIVE, SLOW, FAST }

    @Volatile private var mode = Mode.OFF
    @Volatile private var depth = DEFAULT_DEPTH
    @Volatile private var speedMultiplier = 1f
    @Volatile private var spatialCues = true
    @Volatile private var analysisResetRequested = false
    @Volatile private var publishedAngle = 0f
    @Volatile private var publishedSpeedHz = 0f

    private var sampleRate = 44_100
    private var windowSize = 1
    private var lowPassCoeff = 0f

    // Loudness tracking
    private var windowSum = 0.0
    private var windowFrames = 0
    private var baselineRms = 0f
    private var baselineAge = 0f
    private var energy = 0f

    // Bass onset detection
    private var lowPass = 0f
    private var bassEnvelope = 0f
    private var bassAverage = 0f
    private var beatPulse = 0f
    private var smoothedBeat = 0f
    private var secondsSinceBeat = 1f

    // Motion and gains
    private var phase = 0.0
    private var speedHz = SLOW_HZ
    private var smoothedDepth = 0f
    private var cueAmount = 0f

    // Per-sample ramps (no zipper noise)
    private val bassGain = Ramp(1f)
    private val leftGain = Ramp(1f)
    private val rightGain = Ramp(1f)
    private val sideGain = Ramp(1f)
    private val leftDelay = Ramp(0f)
    private val rightDelay = Ramp(0f)
    private val leftShade = Ramp(0f)
    private val rightShade = Ramp(0f)

    // Far-ear filters and delay lines
    private var shadeCoeff = 0f
    private var leftShadeState = 0f
    private var rightShadeState = 0f
    private val leftRing = FloatArray(RING_SIZE)
    private val rightRing = FloatArray(RING_SIZE)
    private var ringIndex = 0

    fun setMode(mode: Mode) {
        this.mode = mode
    }

    fun setDepth(depth: Float) {
        if (!depth.isNaN()) this.depth = depth.coerceIn(0f, 1f)
    }

    fun setSpeedMultiplier(multiplier: Float) {
        if (!multiplier.isNaN()) speedMultiplier = multiplier.coerceIn(0.5f, 2f)
    }

    /** Inter-ear delay and head/rear shading. Turn off to compare, or for speakers. */
    fun setSpatialCues(enabled: Boolean) {
        spatialCues = enabled
    }

    /**
     * Optional: call on media item transitions, because gapless track changes are not
     * guaranteed to flush. Restarts song analysis without making the pan position jump.
     */
    fun resetForNewTrack() {
        analysisResetRequested = true
    }

    /** Orbit phase in radians, 0..2π. Stereo position is sin(angle): -1 left, +1 right. */
    fun getCurrentPanAngle(): Float = if (mode == Mode.OFF) 0f else publishedAngle

    fun getCurrentSpeedHz(): Float = if (mode == Mode.OFF) 0f else publishedSpeedHz

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.channelCount == 2 &&
            inputAudioFormat.sampleRate > 0
        return if (supported) inputAudioFormat else AudioFormat.NOT_SET
    }

    override fun isActive(): Boolean = super.isActive() && mode != Mode.OFF

    override fun queueInput(inputBuffer: ByteBuffer) {
        val byteCount = inputBuffer.remaining()
        if (byteCount == 0) return
        val output = replaceOutputBuffer(byteCount)

        if (analysisResetRequested) {
            analysisResetRequested = false
            resetAnalysis()
        }

        val activeMode = mode
        if (activeMode == Mode.OFF && smoothedDepth < SILENT_DEPTH) {
            resetEffect()
            output.put(inputBuffer)
            output.flip()
            return
        }

        var framesLeft = byteCount / BYTES_PER_FRAME
        while (framesLeft > 0) {
            val frames = min(framesLeft, CONTROL_FRAMES)
            processBlock(inputBuffer, output, frames, activeMode)
            framesLeft -= frames
        }
        if (inputBuffer.hasRemaining()) {
            output.put(inputBuffer)
        }
        output.flip()
    }

    private fun processBlock(input: ByteBuffer, output: ByteBuffer, frames: Int, activeMode: Mode) {
        val seconds = frames.toFloat() / sampleRate
        val adaptive = activeMode == Mode.AUTO_ADAPTIVE

        // Rotation speed: attack/release smoothing, plus a small smoothed beat nudge.
        val targetHz = when (activeMode) {
            Mode.AUTO_ADAPTIVE -> CALM_HZ + (INTENSE_HZ - CALM_HZ) * energy
            Mode.SLOW -> SLOW_HZ
            Mode.FAST -> FAST_HZ
            Mode.OFF -> speedHz
        }
        val speedTau = if (targetHz > speedHz) SPEED_ATTACK_S else SPEED_RELEASE_S
        speedHz += (targetHz - speedHz) * smoothing(seconds, speedTau)
        smoothedBeat += ((if (adaptive) beatPulse else 0f) - smoothedBeat) *
            smoothing(seconds, BEAT_SMOOTH_S)
        beatPulse *= 1f - smoothing(seconds, BEAT_DECAY_S)

        val effectiveHz = speedHz * (1f + BEAT_BOOST * smoothedBeat) * speedMultiplier
        phase = (phase + TWO_PI * effectiveHz * seconds) % TWO_PI

        // Pan depth: slightly narrower in calm passages.
        val targetDepth = when {
            activeMode == Mode.OFF -> 0f
            adaptive -> depth * (CALM_DEPTH_SCALE + (1f - CALM_DEPTH_SCALE) * energy)
            else -> depth
        }
        val depthTau = if (targetDepth > smoothedDepth) DEPTH_ATTACK_S else DEPTH_RELEASE_S
        smoothedDepth += (targetDepth - smoothedDepth) * smoothing(seconds, depthTau)

        cueAmount += ((if (spatialCues) 1f else 0f) - cueAmount) * smoothing(seconds, CUE_SMOOTH_S)
        aimRamps(frames)

        var bassPeak = 0f
        repeat(frames) {
            val left = input.getShort().toFloat()
            val right = input.getShort().toFloat()
            val mid = (left + right) * 0.5f
            val side = (left - right) * 0.5f

            lowPass += lowPassCoeff * (mid - lowPass)
            bassPeak = max(bassPeak, abs(lowPass) / 32768f)
            // Both channels feed the loudness meter, so out-of-phase material still counts.
            windowSum += (left.toDouble() * left + right.toDouble() * right) / (2.0 * 32768 * 32768)
            if (++windowFrames >= windowSize) analyzeWindow()

            // Bass stays centred, the rest of the mid orbits, and some stereo width survives.
            val bass = lowPass * bassGain.next()
            val high = mid - lowPass
            val width = side * sideGain.next()
            var outLeft = bass + high * leftGain.next() + width
            var outRight = bass + high * rightGain.next() - width

            // Soften the far ear, and both ears when the source is behind.
            leftShadeState += shadeCoeff * (outLeft - leftShadeState)
            rightShadeState += shadeCoeff * (outRight - rightShadeState)
            outLeft += leftShade.next() * (leftShadeState - outLeft)
            outRight += rightShade.next() * (rightShadeState - outRight)

            // The far ear also hears it slightly later.
            leftRing[ringIndex] = outLeft
            rightRing[ringIndex] = outRight
            output.putShort(clamp(delayed(leftRing, leftDelay.next())))
            output.putShort(clamp(delayed(rightRing, rightDelay.next())))
            ringIndex = (ringIndex + 1) and RING_MASK
        }

        detectBeat(bassPeak, seconds)
        publishedAngle = phase.toFloat()
        publishedSpeedHz = effectiveHz
    }

    private fun aimRamps(frames: Int) {
        val d = smoothedDepth
        val position = sin(phase).toFloat() // -1 left, +1 right
        val behind = max(0f, -cos(phase).toFloat())

        // Equal-power pan. alpha stays in 0..π, so neither gain ever turns negative.
        val alpha = (PI / 2) * (1.0 + position)
        val panLeft = SQRT_2 * cos(alpha / 2).toFloat()
        val panRight = SQRT_2 * sin(alpha / 2).toFloat()
        // Headroom for the loudest pan position.
        val headroom = 1f / (1f + d * (SQRT_2 - 1f))

        bassGain.aim(headroom, frames)
        leftGain.aim(headroom * (1f - d + d * panLeft), frames)
        rightGain.aim(headroom * (1f - d + d * panRight), frames)
        sideGain.aim(headroom * (1f - SIDE_REDUCTION * d), frames)

        val cues = d * cueAmount
        val farLeft = max(0f, position)
        val farRight = max(0f, -position)
        val maxDelay = min(ITD_S * sampleRate, (RING_SIZE - 2).toFloat())
        leftDelay.aim(cues * maxDelay * farLeft, frames)
        rightDelay.aim(cues * maxDelay * farRight, frames)
        leftShade.aim(cues * (HEAD_SHADE * farLeft + REAR_SHADE * behind), frames)
        rightShade.aim(cues * (HEAD_SHADE * farRight + REAR_SHADE * behind), frames)
    }

    /** Linearly interpolated read, [delay] samples behind the newest one. */
    private fun delayed(ring: FloatArray, delay: Float): Float {
        val whole = delay.toInt()
        val newer = ring[(ringIndex - whole) and RING_MASK]
        val older = ring[(ringIndex - whole - 1) and RING_MASK]
        return newer + (delay - whole) * (older - newer)
    }

    /** Scores the last window against this song's rolling loudness baseline. */
    private fun analyzeWindow() {
        val rms = sqrt(windowSum / windowFrames).toFloat()
        val seconds = windowFrames.toFloat() / sampleRate
        windowSum = 0.0
        windowFrames = 0

        if (rms < SILENCE_RMS) {
            energy = 0f // Silence must not drag the baseline down.
            return
        }
        // Start from a floored guess so that a quiet intro reads as quiet.
        if (baselineRms == 0f) {
            baselineRms = max(rms, INITIAL_BASELINE_RMS)
            baselineAge = BASELINE_PRIOR_S
        }

        val relativeDb = 20f * log10(rms / baselineRms)
        val relative = ((relativeDb - LOW_DB) / (HIGH_DB - LOW_DB)).coerceIn(0f, 1f)
        val absolute = ((20f * log10(rms) - QUIET_DBFS) / (FULL_DBFS - QUIET_DBFS)).coerceIn(0f, 1f)
        energy = relative * relative * (3f - 2f * relative) * absolute

        // Learn the song's level quickly at first, then settle into a slow average.
        baselineAge += seconds
        val rate = max(seconds / baselineAge, smoothing(seconds, BASELINE_S))
        baselineRms += (rms - baselineRms) * rate
    }

    private fun detectBeat(peak: Float, seconds: Float) {
        val tau = if (peak > bassEnvelope) BASS_ATTACK_S else BASS_RELEASE_S
        bassEnvelope += (peak - bassEnvelope) * smoothing(seconds, tau)
        secondsSinceBeat += seconds

        if (secondsSinceBeat >= BEAT_HOLD_S &&
            bassEnvelope > BASS_FLOOR &&
            bassEnvelope > bassAverage * BEAT_RATIO
        ) {
            beatPulse = 1f
            secondsSinceBeat = 0f
        }
        bassAverage += (bassEnvelope - bassAverage) * smoothing(seconds, BASS_AVERAGE_S)
    }

    @Suppress("OVERRIDE_DEPRECATION") // Also reached through onFlush(StreamMetadata).
    override fun onFlush() {
        if (inputAudioFormat.sampleRate > 0) sampleRate = inputAudioFormat.sampleRate
        resetState()
    }

    override fun onReset() {
        sampleRate = 44_100
        resetState()
    }

    private fun resetState() {
        windowSize = max(1, (sampleRate * WINDOW_S).roundToInt())
        lowPassCoeff = (1.0 - exp(-TWO_PI * BASS_CUTOFF_HZ / sampleRate)).toFloat()
        shadeCoeff = (1.0 - exp(-TWO_PI * SHADE_CUTOFF_HZ / sampleRate)).toFloat()
        analysisResetRequested = false
        resetAnalysis()
        resetEffect()
        phase = 0.0
        speedHz = if (mode == Mode.FAST) FAST_HZ else SLOW_HZ
        smoothedBeat = 0f
        cueAmount = if (spatialCues) 1f else 0f
        publishedAngle = 0f
        publishedSpeedHz = 0f
    }

    /** Returns the audio path to exact pass-through. */
    private fun resetEffect() {
        smoothedDepth = 0f
        bassGain.reset(1f)
        leftGain.reset(1f)
        rightGain.reset(1f)
        sideGain.reset(1f)
        leftDelay.reset(0f)
        rightDelay.reset(0f)
        leftShade.reset(0f)
        rightShade.reset(0f)
        lowPass = 0f
        leftShadeState = 0f
        rightShadeState = 0f
        leftRing.fill(0f)
        rightRing.fill(0f)
        ringIndex = 0
    }

    // lowPass is not cleared here: it is in the audio path, so a mid-stream reset would click.
    private fun resetAnalysis() {
        windowSum = 0.0
        windowFrames = 0
        baselineRms = 0f
        energy = 0f
        bassEnvelope = 0f
        bassAverage = 0f
        beatPulse = 0f
        secondsSinceBeat = 1f
    }

    /** One-pole smoothing coefficient for a step of [seconds] with time constant [tau]. */
    private fun smoothing(seconds: Float, tau: Float): Float = 1f - exp(-seconds / tau)

    private fun clamp(sample: Float): Short =
        sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

    private class Ramp(private var value: Float) {
        private var step = 0f

        fun aim(target: Float, frames: Int) {
            step = (target - value) / frames
        }

        fun next(): Float {
            value += step
            return value
        }

        fun reset(to: Float) {
            value = to
            step = 0f
        }
    }

    private companion object {
        const val BYTES_PER_FRAME = 4
        const val CONTROL_FRAMES = 32
        const val TWO_PI = 2.0 * PI
        const val SQRT_2 = 1.41421356f

        const val DEFAULT_DEPTH = 0.75f
        const val SILENT_DEPTH = 0.001f
        const val CALM_DEPTH_SCALE = 0.85f
        const val DEPTH_ATTACK_S = 0.3f
        const val DEPTH_RELEASE_S = 0.6f

        const val CALM_HZ = 0.065f
        const val INTENSE_HZ = 0.38f
        const val SLOW_HZ = 0.07f
        const val FAST_HZ = 0.32f
        const val SPEED_ATTACK_S = 0.8f
        const val SPEED_RELEASE_S = 2.5f

        const val WINDOW_S = 0.075f
        const val BASELINE_S = 15f
        const val BASELINE_PRIOR_S = 2f
        const val INITIAL_BASELINE_RMS = 0.08f // about -22 dBFS
        const val SILENCE_RMS = 0.002f // about -54 dBFS
        const val LOW_DB = -3f
        const val HIGH_DB = 4f
        const val QUIET_DBFS = -42f
        const val FULL_DBFS = -24f

        const val SIDE_REDUCTION = 0.5f
        const val ITD_S = 0.0006f
        const val HEAD_SHADE = 0.5f
        const val REAR_SHADE = 0.35f
        const val SHADE_CUTOFF_HZ = 3200.0
        const val CUE_SMOOTH_S = 0.3f
        const val RING_SIZE = 256 // enough for ITD_S up to 384 kHz
        const val RING_MASK = RING_SIZE - 1

        const val BASS_CUTOFF_HZ = 150.0
        const val BASS_ATTACK_S = 0.005f
        const val BASS_RELEASE_S = 0.15f
        const val BASS_AVERAGE_S = 1.2f
        const val BASS_FLOOR = 0.02f
        const val BEAT_RATIO = 1.5f
        const val BEAT_HOLD_S = 0.22f
        const val BEAT_DECAY_S = 0.25f
        const val BEAT_SMOOTH_S = 0.04f
        const val BEAT_BOOST = 0.18f
    }
}
