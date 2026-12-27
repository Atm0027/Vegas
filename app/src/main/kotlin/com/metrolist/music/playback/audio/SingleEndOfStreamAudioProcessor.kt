package com.metrolist.music.playback.audio

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor

/**
 * Media3 repite el aviso de fin de canción en cada pasada mientras vacía la cadena. Con el tono por
 * debajo de lo normal, el redondeo de Sonic puede añadir un frame más por aviso y el vaciado no acaba.
 */
internal class SingleEndOfStreamAudioProcessor(
    private val processor: AudioProcessor,
) : AudioProcessor by processor {
    private var endQueued = false

    // La delegación de Kotlin no reenvía los métodos default de Java: hay que hacerlo a mano.
    override fun getDurationAfterProcessorApplied(durationUs: Long): Long =
        processor.getDurationAfterProcessorApplied(durationUs)

    override fun queueEndOfStream() {
        if (endQueued) return
        endQueued = true
        processor.queueEndOfStream()
    }

    // Sonic solo implementa la variante con metadatos; la antigua se traduce a ella.
    @Deprecated("Media3 conserva las dos variantes")
    override fun flush() = flush(AudioProcessor.StreamMetadata.DEFAULT)

    override fun flush(streamMetadata: AudioProcessor.StreamMetadata) {
        endQueued = false
        processor.flush(streamMetadata)
    }

    override fun reset() {
        endQueued = false
        processor.reset()
    }
}

/** La misma cadena, con el [SonicAudioProcessor] protegido contra avisos de fin repetidos. */
internal fun AudioProcessorChain.withSingleSonicEndOfStream(): AudioProcessorChain {
    val chain = this
    val guarded =
        chain.audioProcessors
            .map { if (it is SonicAudioProcessor) SingleEndOfStreamAudioProcessor(it) else it }
            .toTypedArray()
    return object : AudioProcessorChain by chain {
        override fun getAudioProcessors(): Array<AudioProcessor> = guarded
    }
}
