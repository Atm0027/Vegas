package com.metrolist.music.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.google.common.collect.ImmutableList
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class SingleEndOfStreamAudioProcessorTest {
    private val recorder = RecordingProcessor()
    private val processor = SingleEndOfStreamAudioProcessor(recorder)

    @Test
    fun `el final de la cancion se reenvia una sola vez`() {
        repeat(3) { processor.queueEndOfStream() }

        assertEquals(1, recorder.endOfStreamCount)
    }

    @Test
    fun `flush con metadatos rearma el final`() {
        processor.queueEndOfStream()
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        processor.queueEndOfStream()

        assertEquals(1, recorder.flushCount)
        assertEquals(2, recorder.endOfStreamCount)
    }

    @Test
    @Suppress("DEPRECATION")
    fun `flush sin argumentos rearma el final y llega al procesador`() {
        processor.queueEndOfStream()
        processor.flush()
        processor.queueEndOfStream()

        assertEquals(1, recorder.flushCount)
        assertEquals(2, recorder.endOfStreamCount)
    }

    @Test
    fun `reset rearma el final`() {
        processor.queueEndOfStream()
        processor.reset()
        processor.queueEndOfStream()

        assertEquals(1, recorder.resetCount)
        assertEquals(2, recorder.endOfStreamCount)
    }

    @Test
    fun `la duracion la calcula el procesador envuelto`() {
        assertEquals(500L, processor.getDurationAfterProcessorApplied(1_000L))
    }

    @Test
    fun `la cadena solo envuelve el Sonic`() {
        val normalization = VolumeNormalizationAudioProcessor()
        val original = DefaultAudioSink.DefaultAudioProcessorChain(normalization)

        val guarded = original.withSingleSonicEndOfStream()

        assertEquals(original.audioProcessors.size, guarded.audioProcessors.size)
        original.audioProcessors.zip(guarded.audioProcessors).forEach { (before, after) ->
            if (before is SonicAudioProcessor) {
                assertTrue(after is SingleEndOfStreamAudioProcessor)
            } else {
                assertSame(before, after)
            }
        }
        assertSame(guarded.audioProcessors, guarded.audioProcessors)
    }

    @Test
    fun `con el tono bajado la cadena termina de vaciarse`() {
        val stuck = drainScenarios { it }
        val stuckWithGuard = drainScenarios { SingleEndOfStreamAudioProcessor(it) }

        assertTrue("Media3 ya no reproduce el fallo: quizá sobre el envoltorio", stuck.isNotEmpty())
        assertEquals(emptyList<String>(), stuckWithGuard)
    }

    /** Devuelve las combinaciones de tono y duración cuyo vaciado no acaba. */
    private fun drainScenarios(wrap: (SonicAudioProcessor) -> AudioProcessor): List<String> =
        (1..12).map { 2f.pow(-it / 12f) }.flatMap { pitch ->
            (0 until 40).map { 9_600 + it * 137 }.filterNot { frames ->
                val sonic = SonicAudioProcessor().apply { setPitch(pitch) }
                drains(ImmutableList.of(SilenceDetectorAudioProcessor {}, wrap(sonic)), frames)
            }.map { "$pitch/$it" }
        }

    private fun drains(
        processors: ImmutableList<AudioProcessor>,
        frames: Int,
    ): Boolean {
        val pipeline = AudioProcessingPipeline(processors)
        pipeline.configure(INPUT_FORMAT)
        pipeline.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val input = tone(frames)
        while (input.hasRemaining()) {
            pipeline.queueInput(input)
            pipeline.output.let { it.position(it.limit()) }
        }
        pipeline.queueEndOfStream()
        repeat(MAX_DRAIN_PASSES) {
            if (pipeline.isEnded) return true
            pipeline.output.let { it.position(it.limit()) }
        }
        return pipeline.isEnded
    }

    private fun tone(frames: Int): ByteBuffer =
        ByteBuffer
            .allocateDirect(frames * INPUT_FORMAT.bytesPerFrame)
            .order(ByteOrder.nativeOrder())
            .apply {
                repeat(frames) { frame ->
                    val sample = (Math.sin(frame * 0.06) * 12_000).toInt().toShort()
                    repeat(INPUT_FORMAT.channelCount) { putShort(sample) }
                }
                flip()
            }

    private class RecordingProcessor : AudioProcessor {
        var endOfStreamCount = 0
        var flushCount = 0
        var resetCount = 0

        override fun getDurationAfterProcessorApplied(durationUs: Long): Long = durationUs / 2

        override fun configure(inputAudioFormat: AudioProcessor.AudioFormat) = inputAudioFormat

        override fun isActive() = true

        override fun queueInput(inputBuffer: ByteBuffer) = Unit

        override fun queueEndOfStream() {
            endOfStreamCount++
        }

        override fun getOutput(): ByteBuffer = AudioProcessor.EMPTY_BUFFER

        override fun isEnded() = false

        @Deprecated("Media3 conserva las dos variantes")
        override fun flush() {
            flushCount++
        }

        override fun flush(streamMetadata: AudioProcessor.StreamMetadata) {
            flushCount++
        }

        override fun reset() {
            resetCount++
        }
    }

    private companion object {
        const val MAX_DRAIN_PASSES = 500
        val INPUT_FORMAT = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
    }
}
