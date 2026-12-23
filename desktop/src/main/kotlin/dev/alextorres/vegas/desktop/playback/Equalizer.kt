/**
 * Vegas desktop: ten-band equalizer. Peaking filters from Robert Bristow-Johnson's Audio EQ Cookbook,
 * the same kind the phone uses, applied to the decoded audio before it reaches the output device.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.playback

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Serializable
data class EqualizerSettings(
    val enabled: Boolean = false,
    /** Decibels for each of [BANDS]. */
    val gains: List<Float> = FLAT,
) {
    fun gain(band: Int): Float = gains.getOrElse(band) { 0f }.coerceIn(-MAX_GAIN, MAX_GAIN)

    fun withGain(band: Int, gain: Float) =
        copy(gains = BANDS.indices.map { if (it == band) gain.coerceIn(-MAX_GAIN, MAX_GAIN) else gain(it) })

    companion object {
        /** Centre frequencies, in Hz. */
        val BANDS = listOf(31, 62, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000)
        const val MAX_GAIN = 12f
        val FLAT = List(BANDS.size) { 0f }
    }
}

enum class EqualizerPreset(val label: String, vararg gains: Int) {
    FLAT("Plano", 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    BASS("Más graves", 6, 5, 4, 2, 0, 0, 0, 0, 0, 0),
    TREBLE("Más agudos", 0, 0, 0, 0, 0, 1, 2, 4, 5, 6),
    VOICE("Voz", -3, -2, -1, 1, 3, 4, 4, 2, 0, -1),
    POP("Pop", -1, 0, 1, 3, 4, 3, 1, 0, 0, -1),
    ROCK("Rock", 5, 4, 2, 0, -1, -1, 1, 3, 4, 4),
    ELECTRONIC("Electrónica", 5, 4, 2, 0, -2, 0, 1, 2, 4, 5),
    CLASSICAL("Clásica", 3, 2, 1, 0, 0, 0, -1, 0, 2, 3),
    ;

    val gains: List<Float> = gains.map { it.toFloat() }

    companion object {
        fun of(settings: EqualizerSettings): EqualizerPreset? =
            entries.find { preset -> preset.gains.indices.all { preset.gains[it] == settings.gain(it) } }
    }
}

/** Filters interleaved stereo in place. One per decoder: it remembers the last samples of each channel. */
class EqualizerFilter(private val sampleRate: Int) {
    private val bands = EqualizerSettings.BANDS.size

    /** b0, b1, b2, a1, a2 of every band. */
    private val coefficients = DoubleArray(bands * 5)

    /** x1, x2, y1, y2 of every band and channel. */
    private val history = DoubleArray(bands * CHANNELS * 4)
    private var preamp = 1.0
    private var applied: EqualizerSettings? = null
    private val active get() = applied?.enabled == true

    fun process(samples: ShortArray, count: Int, settings: EqualizerSettings) {
        if (settings !== applied) apply(settings)
        if (!active) return
        for (i in 0 until count) {
            var value = samples[i] * preamp
            for (band in 0 until bands) {
                val c = band * 5
                val h = (band * CHANNELS + i % CHANNELS) * 4
                val out = coefficients[c] * value + coefficients[c + 1] * history[h] + coefficients[c + 2] * history[h + 1] -
                    coefficients[c + 3] * history[h + 2] - coefficients[c + 4] * history[h + 3]
                history[h + 1] = history[h]
                history[h] = value
                history[h + 3] = history[h + 2]
                history[h + 2] = out
                value = out
            }
            samples[i] = value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    /** After a jump in the song the last samples have nothing to do with the next ones. */
    fun reset() = history.fill(0.0)

    private fun apply(settings: EqualizerSettings) {
        // Moving a slider keeps the history, so the sound does not click.
        if (!active) reset()
        applied = settings
        if (!settings.enabled) return
        EqualizerSettings.BANDS.forEachIndexed { band, frequency -> peaking(band, frequency.toDouble(), settings.gain(band).toDouble()) }
        preamp = 10.0.pow(-peakGain() / 20)
    }

    private fun peaking(band: Int, frequency: Double, gain: Double) {
        val a = 10.0.pow(gain / 40)
        val omega = 2 * PI * frequency / sampleRate
        val alpha = sin(omega) / (2 * Q)
        val a0 = 1 + alpha / a
        val c = band * 5
        coefficients[c] = (1 + alpha * a) / a0
        coefficients[c + 1] = -2 * cos(omega) / a0
        coefficients[c + 2] = (1 - alpha * a) / a0
        coefficients[c + 3] = -2 * cos(omega) / a0
        coefficients[c + 4] = (1 - alpha / a) / a0
    }

    /** How much the loudest frequency is raised, in dB: that much is taken off first, so nothing distorts. */
    private fun peakGain(): Double =
        (0..RESPONSE_POINTS).maxOf { i -> responseDb(20.0 * 1000.0.pow(i.toDouble() / RESPONSE_POINTS)) }.coerceAtLeast(0.0)

    private fun responseDb(frequency: Double): Double {
        val w = 2 * PI * frequency / sampleRate
        return (0 until bands).sumOf { band ->
            val c = band * 5
            10 * log10(
                power(coefficients[c], coefficients[c + 1], coefficients[c + 2], w) / power(1.0, coefficients[c + 3], coefficients[c + 4], w),
            )
        }
    }

    /** Squared size of k0 + k1·z⁻¹ + k2·z⁻² at the angle [w]. */
    private fun power(k0: Double, k1: Double, k2: Double, w: Double): Double {
        val re = k0 + k1 * cos(w) + k2 * cos(2 * w)
        val im = k1 * sin(w) + k2 * sin(2 * w)
        return re * re + im * im
    }

    private companion object {
        const val CHANNELS = 2
        const val Q = 1.41
        const val RESPONSE_POINTS = 240
    }
}
