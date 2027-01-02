package com.fluxmusic.app.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Song-adaptive "8D" audio for 16-bit stereo PCM, designed for headphones.
 *
 * [Mode] sets how fast things move and [Placement] sets where. Bass stays centred.
 * Media3 reads [isActive] on flush: after switching from OFF, seek to the current position.
 */
@OptIn(UnstableApi::class)
class AdaptiveEightDAudioProcessor : BaseAudioProcessor() {

    enum class Mode { OFF, AUTO_ADAPTIVE, SLOW, FAST }

    enum class Placement { ORBIT_360, FORWARD, BACKWARD, MIDDLE_TO_BOTH_SIDES }

    @Volatile private var mode = Mode.OFF
    @Volatile private var placement = Placement.ORBIT_360
    @Volatile private var publishedHold = 0f
    @Volatile private var publishedSpread = 0f
    @Volatile private var depth = 0.75f
    @Volatile private var speedMultiplier = 1f
    @Volatile private var spatialCues = true
    @Volatile private var newTrackRequested = false
    @Volatile private var publishedAngle = 0f
    @Volatile private var publishedSpeedHz = 0f
    @Volatile private var publishedBpm = 0f

    private var sampleRate = 44_100

    // Audio filters
    private var subCoeff = 0f
    private var highCoeff = 0f
    private var kickCoeff = 0f
    private var voiceFloorCoeff = 0f
    private var voiceTopCoeff = 0f
    private var shadeCoeff = 0f
    private var low1 = 0f
    private var low2 = 0f
    private var low3 = 0f
    private var presenceLow = 0f
    private var shadeLeft = 0f
    private var shadeRight = 0f

    // Inter-ear delay and room
    private val itdLeft = FloatArray(ITD_SIZE)
    private val itdRight = FloatArray(ITD_SIZE)
    private var itdIndex = 0
    private var room = FloatArray(1)
    private var tail = FloatArray(1)
    private var roomIndex = 0
    private var tailDamp = 0f
    private var limiter = 1f
    private var limiterRelease = 0f

    // Analysis, updated every hop of about 12 ms
    private var hopSize = 512
    private var hopSeconds = 0.0116f
    private var hopFrames = 0
    private var fullSum = 0f
    private var lowSum = 0f
    private var highSum = 0f
    private var lowEnvelope = 0f
    private var highEnvelope = 0f
    private var previousLowDb = GATE_DB
    private var previousHighDb = GATE_DB
    private val onsets = FloatArray(HISTORY)
    private val ordered = FloatArray(HISTORY)
    private var onsetIndex = 0
    private var onsetCount = 0
    private var hopsSinceTempo = 0
    private var onsetMean = 0f
    private var onsetDeviation = 0f
    private var sinceHit = 1f
    private var bpm = 0f
    private var candidateBpm = 0f
    private val loudness = Range()
    private val bass = Range()
    private var loudDb = GATE_DB
    private var bassDb = GATE_DB
    private var bassHistoryDb = GATE_DB
    private var heardSeconds = 0f
    private var sinceDrop = 100f
    private var intensity = 0f
    private var beatsPerTurn = 8

    // Speech detection
    private var sub1 = 0f
    private var sub2 = 0f
    private var sub3 = 0f
    private var voiceFloor = 0f
    private var voiceBand = 0f
    private var subSum = 0f
    private var voiceSum = 0f
    private var previousSubDb = GATE_DB
    private var voiceShortDb = GATE_DB
    private var voiceLongDb = GATE_DB
    private var speechEvidence = 0f
    private var pauseSeconds = 0f
    private var speechDetected = false

    // Motion
    private val weights = FloatArray(Placement.values().size)
    private var speechHold = 0f
    private var phase = 0.0
    private var direction = 1
    private var smoothedDirection = 1f
    private var speedHz = 0.15f
    private var hitPulse = 0f
    private var dropPulse = 0f
    private var amount = 0f
    private var blend = 0f
    private var cueAmount = 0f
    private var effectDirty = false

    private val spreadGain = Ramp()
    private val blendRamp = Ramp()
    private val leftGain = Ramp()
    private val rightGain = Ramp()
    private val bassGain = Ramp()
    private val sideGain = Ramp()
    private val leftDelay = Ramp()
    private val rightDelay = Ramp()
    private val leftShade = Ramp()
    private val rightShade = Ramp()
    private val roomLeft = Ramp()
    private val roomRight = Ramp()

    fun setMode(mode: Mode) {
        this.mode = mode
    }

    /** Safe to change during playback: placements crossfade. */
    fun setPlacement(placement: Placement) {
        this.placement = placement
    }

    fun getPlacement(): Placement = placement

    /** 0..1: how firmly BACKWARD is holding still for speech. */
    fun getCurrentSpeechHold(): Float = if (mode == Mode.OFF) 0f else publishedHold

    /** 0..1: current widening in MIDDLE_TO_BOTH_SIDES. */
    fun getActiveSpread(): Float = if (mode == Mode.OFF) 0f else publishedSpread

    fun setDepth(depth: Float) {
        if (!depth.isNaN()) this.depth = depth.coerceIn(0f, 1f)
    }

    fun setSpeedMultiplier(multiplier: Float) {
        if (!multiplier.isNaN()) speedMultiplier = multiplier.coerceIn(0.5f, 2f)
    }

    /** Delay, shading and room. Without them the effect is plain panning. */
    fun setSpatialCues(enabled: Boolean) {
        spatialCues = enabled
    }

    /** Call on media item transitions: gapless track changes may not flush. */
    fun resetForNewTrack() {
        newTrackRequested = true
    }

    /** Apparent direction in radians: 0 front, π/2 right, π behind, 3π/2 left. */
    fun getCurrentPanAngle(): Float = if (mode == Mode.OFF) 0f else publishedAngle

    fun getCurrentSpeedHz(): Float = if (mode == Mode.OFF) 0f else publishedSpeedHz

    /** Estimated tempo, or 0 while still listening. May be half or double the notated tempo. */
    fun getCurrentBpm(): Float = if (mode == Mode.OFF) 0f else publishedBpm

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

        if (newTrackRequested) {
            newTrackRequested = false
            resetAnalysis()
        }

        val activeMode = mode
        if (activeMode == Mode.OFF && blend < 0.001f) {
            if (effectDirty) resetEffect()
            output.put(inputBuffer)
        } else {
            var framesLeft = byteCount / 4
            while (framesLeft > 0) {
                val frames = min(framesLeft, CONTROL_FRAMES)
                updateMotion(frames, activeMode)
                render(inputBuffer, output, frames)
                framesLeft -= frames
            }
        }
        if (inputBuffer.hasRemaining()) output.put(inputBuffer) // unaligned trailing bytes
        output.flip()
    }

    private fun updateMotion(frames: Int, activeMode: Mode) {
        val seconds = frames.toFloat() / sampleRate
        val adaptive = activeMode == Mode.AUTO_ADAPTIVE
        val drive = max(intensity, dropPulse)

        val targetHz = when (activeMode) {
            Mode.AUTO_ADAPTIVE ->
                if (bpm > 0f) bpm / 60f / (if (dropPulse > 0.4f) 4 else beatsPerTurn)
                else 0.08f + 0.35f * drive
            Mode.SLOW -> 0.07f
            Mode.FAST -> 0.32f
            Mode.OFF -> speedHz
        }
        speedHz += (targetHz - speedHz) * smoothing(seconds, if (targetHz > speedHz) 0.5f else 1.5f)
        hitPulse *= 1f - smoothing(seconds, 0.12f)
        dropPulse *= 1f - smoothing(seconds, 4f)
        // A drop reversal eases through zero instead of snapping.
        smoothedDirection += ((if (adaptive) direction else 1) - smoothedDirection) *
            smoothing(seconds, 0.15f)

        // Placement weights always sum to 1, so switching is a crossfade.
        val selected = placement.ordinal
        val fade = smoothing(seconds, 0.25f)
        for (i in weights.indices) weights[i] += ((if (i == selected) 1f else 0f) - weights[i]) * fade
        val orbit = weights[Placement.ORBIT_360.ordinal]
        val front = weights[Placement.FORWARD.ordinal]
        val back = weights[Placement.BACKWARD.ordinal]
        val middle = weights[Placement.MIDDLE_TO_BOTH_SIDES.ordinal]

        val holdTarget = if (speechDetected) 1f else 0f
        speechHold += (holdTarget - speechHold) *
            smoothing(seconds, if (holdTarget > speechHold) 0.5f else 0.1f)
        val hold = speechHold * back

        val surge = if (adaptive) 0.75f + 1.4f * hitPulse else 1f
        val hz = speedHz * surge * speedMultiplier * (1f - hold)
        phase += TWO_PI * hz * smoothedDirection * seconds
        // While holding, settle the sweep on centre so that release starts from there.
        val centre = (phase / PI).roundToInt() * PI
        phase += (centre - phase) * hold * smoothing(seconds, 0.8f)
        phase = (phase % TWO_PI + TWO_PI) % TWO_PI

        val targetAmount = when {
            activeMode == Mode.OFF -> amount
            adaptive -> depth * (0.7f + 0.3f * drive)
            else -> depth
        }
        amount += (targetAmount - amount) * smoothing(seconds, 0.4f)
        blend += ((if (activeMode == Mode.OFF) 0f else 1f) - blend) * smoothing(seconds, 0.25f)
        cueAmount += ((if (spatialCues) 1f else 0f) - cueAmount) * smoothing(seconds, 0.3f)

        // Direction of the source: x is left/right, z is front/back.
        val swing = sin(phase)
        val frontAngle = (PI / 2) * swing
        val backAngle = PI + (PI / 2) * swing * (1f - speechHold)
        val x = orbit * sin(phase) + front * sin(frontAngle) + back * sin(backAngle)
        val z = orbit * cos(phase) + front * cos(frontAngle) + back * cos(backAngle) + middle
        val position = x.toFloat().coerceIn(-1f, 1f)
        // BACKWARD keeps some rear shading even at the ends of its arc.
        val behind = orbit * max(0f, -cos(phase).toFloat()) +
            back * (0.35f + 0.65f * max(0f, -cos(backAngle).toFloat()))

        // Breathing: 0 -> widest -> 0 once per cycle.
        val breath = 0.5f - 0.5f * cos(phase).toFloat()
        val spread = middle * amount * (0.7f + 0.3f * drive) * breath
        val sideMix = 0.85f * spread
        val norm = 1f / sqrt(1f + sideMix * sideMix)

        val farLeft = max(0f, position)
        val farRight = max(0f, -position)
        val alpha = (PI / 2) * (1.0 + position)
        val panning = 1f - middle
        val headroom = 1f / (1f + amount * 0.414f * panning)
        val distance = headroom * (1f - 0.25f * amount * behind * (1f - 0.5f * hold))
        val cues = amount * cueAmount
        val rearShade = REAR_SHADE * (1f - 0.5f * hold)
        val maxDelay = min(ITD_S * sampleRate, (ITD_SIZE - 2).toFloat())
        val wet = cues * (0.16f + 0.16f * behind) * panning * (1f - 0.5f * hold)

        blendRamp.aim(blend, frames)
        leftGain.aim(
            distance * norm * (1f - amount + amount * 1.414f * cos(alpha / 2).toFloat()), frames,
        )
        rightGain.aim(
            distance * norm * (1f - amount + amount * 1.414f * sin(alpha / 2).toFloat()), frames,
        )
        spreadGain.aim(distance * norm * sideMix, frames)
        bassGain.aim(headroom, frames)
        sideGain.aim(
            headroom * (panning * (1f - 0.5f * amount) + middle * (1f + 0.7f * spread)), frames,
        )
        leftDelay.aim(cues * maxDelay * farLeft, frames)
        rightDelay.aim(cues * maxDelay * farRight, frames)
        leftShade.aim(min(0.85f, cues * (HEAD_SHADE * farLeft + rearShade * behind)), frames)
        rightShade.aim(min(0.85f, cues * (HEAD_SHADE * farRight + rearShade * behind)), frames)
        // Reflections are stronger on the side opposite the source.
        roomLeft.aim(wet * (1f + 0.5f * position), frames)
        roomRight.aim(wet * (1f - 0.5f * position), frames)

        val angle = atan2(x, z)
        publishedAngle = (if (angle < 0) angle + TWO_PI else angle).toFloat()
        publishedSpeedHz = hz
        publishedBpm = bpm
        publishedHold = hold
        publishedSpread = spread
    }

    private fun render(input: ByteBuffer, output: ByteBuffer, frames: Int) {
        effectDirty = true
        val mask = room.size - 1
        repeat(frames) {
            val rawLeft = input.getShort().toFloat()
            val rawRight = input.getShort().toFloat()
            val mid = (rawLeft + rawRight) * 0.5f
            val side = (rawLeft - rawRight) * 0.5f

            // 150 Hz crossover, 12 dB/octave, whose two bands add back to the input exactly.
            low1 += subCoeff * (mid - low1)
            low2 += subCoeff * (low1 - low2)
            low3 += subCoeff * (low2 - low3)
            val low = 3f * low2 - 2f * low3
            val moving = mid - low
            analyze(rawLeft, rawRight, mid, low)

            // Early reflections and a short damped tail place the sound outside the head.
            room[roomIndex] = moving
            val echo = tail[(roomIndex - tapTail) and mask]
            tailDamp += 0.4f * (echo - tailDamp)
            tail[roomIndex] = moving * 0.5f + tailDamp * 0.45f
            val reflectLeft = room[(roomIndex - tapA) and mask] * 0.6f +
                room[(roomIndex - tapC) and mask] * 0.3f + tail[(roomIndex - tapD) and mask] * 0.35f
            val reflectRight = room[(roomIndex - tapB) and mask] * 0.6f +
                room[(roomIndex - tapD) and mask] * 0.3f + tail[(roomIndex - tapE) and mask] * 0.35f
            roomIndex = (roomIndex + 1) and mask

            // Micro-Haas spread: added to one ear and subtracted from the other, so that
            // it cancels in a mono downmix and leaves the centre signal intact.
            val spread = room[(roomIndex - 1 - tapSpread) and mask] * spreadGain.next()
            var left = moving * leftGain.next() + spread
            var right = moving * rightGain.next() - spread
            shadeLeft += shadeCoeff * (left - shadeLeft)
            shadeRight += shadeCoeff * (right - shadeRight)
            left += leftShade.next() * (shadeLeft - left)
            right += rightShade.next() * (shadeRight - right)
            itdLeft[itdIndex] = left
            itdRight[itdIndex] = right
            left = delayed(itdLeft, leftDelay.next())
            right = delayed(itdRight, rightDelay.next())
            itdIndex = (itdIndex + 1) and (ITD_SIZE - 1)

            val centre = low * bassGain.next()
            val width = side * sideGain.next()
            left += centre + width + reflectLeft * roomLeft.next()
            right += centre - width + reflectRight * roomRight.next()

            // Fades between untouched audio and the effect when toggled.
            val mix = blendRamp.next()
            left = rawLeft + mix * (left - rawLeft)
            right = rawRight + mix * (right - rawRight)

            // Linked peak limiter: prevents overs without shifting the stereo position.
            val peak = max(abs(left), abs(right))
            limiter += (1f - limiter) * limiterRelease
            if (peak * limiter > CEILING) limiter = CEILING / peak
            output.putShort(toShort(left * limiter))
            output.putShort(toShort(right * limiter))
        }
    }

    private var tapA = 1
    private var tapB = 1
    private var tapC = 1
    private var tapD = 1
    private var tapE = 1
    private var tapTail = 1
    private var tapSpread = 1

    private fun delayed(ring: FloatArray, delay: Float): Float {
        val whole = delay.toInt()
        val newer = ring[(itdIndex - whole) and (ITD_SIZE - 1)]
        val older = ring[(itdIndex - whole - 1) and (ITD_SIZE - 1)]
        return newer + (delay - whole) * (older - newer)
    }

    private fun analyze(left: Float, right: Float, mid: Float, low: Float) {
        sub1 += kickCoeff * (mid - sub1)
        sub2 += kickCoeff * (sub1 - sub2)
        sub3 += kickCoeff * (sub2 - sub3)
        voiceFloor += voiceFloorCoeff * (mid - voiceFloor)
        voiceBand += voiceTopCoeff * (mid - voiceFloor - voiceBand)
        subSum += sub3 * sub3
        voiceSum += voiceBand * voiceBand
        presenceLow += highCoeff * (mid - presenceLow)
        val presence = mid - presenceLow
        fullSum += (left * left + right * right) * 0.5f
        lowSum += low * low
        highSum += presence * presence
        if (++hopFrames < hopSize) return

        val scale = 1f / (hopSize * 32768f * 32768f)
        val full = decibels(fullSum * scale)
        lowEnvelope += (lowSum * scale - lowEnvelope) * 0.45f
        highEnvelope += (highSum * scale - highEnvelope) * 0.45f
        detectSpeech(full, decibels(subSum * scale), decibels(voiceSum * scale))
        fullSum = 0f
        lowSum = 0f
        highSum = 0f
        subSum = 0f
        voiceSum = 0f
        hopFrames = 0

        // Onset strength: rises in bass (kicks) and presence (snare, cowbell).
        val lowDb = decibels(lowEnvelope)
        val highDb = decibels(highEnvelope)
        val onset = max(0f, lowDb - previousLowDb) + 0.7f * max(0f, highDb - previousHighDb)
        previousLowDb = lowDb
        previousHighDb = highDb
        detectHit(onset)
        trackIntensity(full, lowDb)

        onsets[onsetIndex] = onset
        onsetIndex = (onsetIndex + 1) % HISTORY
        onsetCount = min(onsetCount + 1, HISTORY)
        if (++hopsSinceTempo >= HISTORY / 8 && onsetCount >= HISTORY / 2) {
            hopsSinceTempo = 0
            estimateTempo()
        }
    }

    private fun detectHit(onset: Float) {
        sinceHit += hopSeconds
        if (sinceHit > 0.22f && onset > 1.2f && onset > onsetMean + 1.8f * onsetDeviation) {
            hitPulse = 1f
            sinceHit = 0f
        }
        onsetMean += (onset - onsetMean) * 0.012f
        onsetDeviation += (abs(onset - onsetMean) - onsetDeviation) * 0.012f
    }

    /** Speech or a bare vocal: voice band dominant and steady, with no kick or sub-bass. */
    private fun detectSpeech(fullDb: Float, subDb: Float, voiceDb: Float) {
        val rise = subDb - previousSubDb
        previousSubDb = subDb
        if (fullDb <= GATE_DB + 10f) {
            // Ride through pauses between sentences, but not through long silence.
            pauseSeconds += hopSeconds
            if (pauseSeconds > 1.5f) {
                speechEvidence = 0f
                speechDetected = false
            }
            return
        }
        pauseSeconds = 0f
        if (voiceLongDb <= GATE_DB) {
            voiceShortDb = voiceDb
            voiceLongDb = voiceDb
        }
        voiceShortDb += (voiceDb - voiceShortDb) * smoothing(hopSeconds, 0.4f)
        voiceLongDb += (voiceDb - voiceLongDb) * smoothing(hopSeconds, 2f)

        // The level check stops the dB floor from reading as sub-bass in quiet gaps.
        val hasSub = subDb > GATE_DB + 4f && subDb - fullDb > -12f
        val speechLike = !hasSub && voiceDb - fullDb > -7f && abs(voiceShortDb - voiceLongDb) < 7f
        speechEvidence = when {
            hasSub && rise > 3f -> 0f // a kick releases the hold at once
            speechLike -> min(2.2f, speechEvidence + hopSeconds)
            else -> max(0f, speechEvidence - 1.5f * hopSeconds)
        }
        if (speechEvidence >= 1.7f) speechDetected = true
        if (speechEvidence < 1f) speechDetected = false
    }

    /** Scores loudness and bass against the range this song has actually used. */
    private fun trackIntensity(fullDb: Float, lowDb: Float) {
        loudDb += (fullDb - loudDb) * smoothing(hopSeconds, 0.4f)
        bassDb += (lowDb - bassDb) * smoothing(hopSeconds, 0.4f)
        if (fullDb <= GATE_DB + 1f) {
            intensity = 0f
        } else {
            heardSeconds += hopSeconds
            val absolute = ((loudDb + 30f) / 20f).coerceIn(0f, 1f)
            val score = if (heardSeconds < 1f) 0.4f else
                0.45f * loudness.score(loudDb, hopSeconds) +
                    0.45f * bass.score(bassDb, hopSeconds) + 0.1f * absolute
            intensity += (score - intensity) * smoothing(hopSeconds, 0.6f)
        }

        // Hysteresis keeps the orbit from flickering between speeds.
        beatsPerTurn = when {
            intensity > 0.72f -> 4
            intensity < 0.3f -> 16
            intensity in 0.36f..0.66f -> 8
            else -> beatsPerTurn
        }

        // A drop is bass returning well above what the last few seconds held.
        sinceDrop += hopSeconds
        if (heardSeconds > 4f && sinceDrop > 8f && bassDb > GATE_DB + 20f && bassDb - bassHistoryDb > 9f) {
            direction = -direction
            dropPulse = 1f
            sinceDrop = 0f
        }
        bassHistoryDb += (bassDb - bassHistoryDb) * smoothing(hopSeconds, 3f)
    }

    /** Autocorrelation of the last 8 s of onsets, searched over 70..180 BPM. */
    private fun estimateTempo() {
        var mean = 0f
        for (i in 0 until onsetCount) {
            ordered[i] = onsets[(onsetIndex - onsetCount + i + HISTORY) % HISTORY]
            mean += ordered[i]
        }
        mean /= onsetCount
        var energy = 0f
        for (i in 0 until onsetCount) {
            ordered[i] -= mean
            energy += ordered[i] * ordered[i]
        }
        if (energy <= 0f) return
        energy /= onsetCount

        fun correlation(lag: Int): Float {
            var sum = 0f
            for (i in lag until onsetCount) sum += ordered[i] * ordered[i - lag]
            return sum / (onsetCount - lag)
        }

        val hopRate = 1f / hopSeconds
        var bestLag = 0
        var bestScore = 0f
        for (lag in (hopRate * 60f / 180f).toInt()..(hopRate * 60f / 70f).toInt()) {
            val octave = ln(hopRate * 60f / lag / 130f) / ln(2f)
            val preference = exp(-0.5f * (octave / 0.9f) * (octave / 0.9f))
            val score = (correlation(lag) + 0.5f * correlation(lag * 2)) * preference
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }
        if (bestLag == 0 || correlation(bestLag) < 0.08f * energy) return

        val before = correlation(bestLag - 1)
        val peak = correlation(bestLag)
        val after = correlation(bestLag + 1)
        val curve = before - 2f * peak + after
        val offset = if (curve < 0f) (0.5f * (before - after) / curve).coerceIn(-0.5f, 0.5f) else 0f
        val estimate = hopRate * 60f / (bestLag + offset)

        // Small changes glide; a new tempo has to be heard twice.
        if (bpm > 0f && abs(estimate - bpm) < bpm * 0.06f) {
            bpm += (estimate - bpm) * 0.3f
        } else if (abs(estimate - candidateBpm) < estimate * 0.06f) {
            bpm = estimate
        }
        candidateBpm = estimate
    }

    @Suppress("OVERRIDE_DEPRECATION") // Also reached through onFlush(StreamMetadata).
    override fun onFlush() {
        if (inputAudioFormat.sampleRate > 0) sampleRate = inputAudioFormat.sampleRate
        resetAll()
    }

    override fun onReset() {
        sampleRate = 44_100
        resetAll()
    }

    private fun resetAll() {
        subCoeff = coefficient(150f)
        kickCoeff = coefficient(80f)
        voiceFloorCoeff = coefficient(300f)
        voiceTopCoeff = coefficient(3000f)
        highCoeff = coefficient(2000f)
        shadeCoeff = coefficient(3200f)
        limiterRelease = smoothing(1f / sampleRate, 0.15f)
        hopSize = max(1, (sampleRate * 0.0116f).roundToInt())
        hopSeconds = hopSize.toFloat() / sampleRate
        tapA = samples(0.011f)
        tapB = samples(0.014f)
        tapC = samples(0.019f)
        tapD = samples(0.027f)
        tapE = samples(0.033f)
        tapTail = samples(0.041f)
        tapSpread = samples(0.009f)
        var size = 1
        while (size <= tapTail) size *= 2
        if (room.size != size) {
            room = FloatArray(size)
            tail = FloatArray(size)
        }
        newTrackRequested = false
        resetAnalysis()
        resetEffect()
        phase = 0.0
        direction = 1
        smoothedDirection = 1f
        speedHz = if (mode == Mode.FAST) 0.32f else 0.15f
        cueAmount = if (spatialCues) 1f else 0f
        publishedAngle = 0f
        publishedSpeedHz = 0f
        publishedBpm = 0f
        publishedHold = 0f
        publishedSpread = 0f
        for (i in weights.indices) weights[i] = if (i == placement.ordinal) 1f else 0f
    }

    private fun resetEffect() {
        low1 = 0f
        low2 = 0f
        low3 = 0f
        speechHold = 0f
        shadeLeft = 0f
        shadeRight = 0f
        tailDamp = 0f
        itdLeft.fill(0f)
        itdRight.fill(0f)
        room.fill(0f)
        tail.fill(0f)
        itdIndex = 0
        roomIndex = 0
        limiter = 1f
        amount = 0f
        blend = 0f
        listOf(leftGain, rightGain, bassGain, sideGain).forEach { it.reset(1f) }
        listOf(
            blendRamp, spreadGain, leftDelay, rightDelay,
            leftShade, rightShade, roomLeft, roomRight,
        ).forEach { it.reset(0f) }
        effectDirty = false
    }

    private fun resetAnalysis() {
        sub1 = 0f
        sub2 = 0f
        sub3 = 0f
        voiceFloor = 0f
        voiceBand = 0f
        subSum = 0f
        voiceSum = 0f
        previousSubDb = GATE_DB
        voiceShortDb = GATE_DB
        voiceLongDb = GATE_DB
        speechEvidence = 0f
        pauseSeconds = 0f
        speechDetected = false
        presenceLow = 0f
        hopFrames = 0
        fullSum = 0f
        lowSum = 0f
        highSum = 0f
        lowEnvelope = 0f
        highEnvelope = 0f
        previousLowDb = GATE_DB
        previousHighDb = GATE_DB
        onsetIndex = 0
        onsetCount = 0
        hopsSinceTempo = 0
        onsetMean = 0f
        onsetDeviation = 0f
        sinceHit = 1f
        bpm = 0f
        candidateBpm = 0f
        loudness.reset()
        bass.reset()
        loudDb = GATE_DB
        bassDb = GATE_DB
        bassHistoryDb = GATE_DB
        heardSeconds = 0f
        sinceDrop = 100f
        intensity = 0f
        beatsPerTurn = 8
        hitPulse = 0f
        dropPulse = 0f
    }

    private fun samples(seconds: Float) = max(1, (seconds * sampleRate).roundToInt())

    private fun coefficient(hz: Float) = (1.0 - exp(-TWO_PI * hz / sampleRate)).toFloat()

    private fun smoothing(seconds: Float, tau: Float) = 1f - exp(-seconds / tau)

    private fun decibels(power: Float) = max(GATE_DB, 10f * log10(power + 1e-12f))

    private fun toShort(sample: Float) = sample.roundToInt().coerceIn(-32768, 32767).toShort()

    /** Floor and ceiling of a level over the song. A steady song scores 0.5. */
    private class Range {
        private var floor = 0f
        private var ceiling = 0f
        private var empty = true

        fun score(db: Float, seconds: Float): Float {
            if (empty) {
                floor = db
                ceiling = db
                empty = false
            }
            val relax = 1f - exp(-seconds / 45f)
            floor = if (db < floor) db else floor + (db - floor) * relax
            ceiling = if (db > ceiling) db else ceiling + (db - ceiling) * relax
            val span = max(ceiling - floor, 8f)
            return (0.5f + (db - (floor + ceiling) * 0.5f) / span).coerceIn(0f, 1f)
        }

        fun reset() {
            empty = true
        }
    }

    /** Per-sample ramp between control updates, to avoid zipper noise. */
    private class Ramp {
        private var value = 0f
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
        const val TWO_PI = 2.0 * PI
        const val CONTROL_FRAMES = 32
        const val ITD_SIZE = 256
        const val HISTORY = 688 // about 8 s of hops
        const val GATE_DB = -66f
        const val ITD_S = 0.0006f
        const val HEAD_SHADE = 0.55f
        const val REAR_SHADE = 0.75f
        const val CEILING = 32_600f
    }
}
