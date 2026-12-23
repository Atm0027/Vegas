/**
 * Vegas desktop: song lyrics, with a time for each line when they are synced (LRC).
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.lyrics

data class LyricLine(val timeMs: Long?, val text: String)

data class Lyrics(val lines: List<LyricLine>) {
    val synced: Boolean get() = lines.firstOrNull()?.timeMs != null

    /** The line being sung at [positionMs]; -1 before the first one or when the lyrics have no times. */
    fun lineAt(positionMs: Long): Int = if (synced) lines.indexOfLast { it.timeMs!! <= positionMs } else -1

    companion object {
        private val timeTag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
        private val infoTag = Regex("""^\[[a-zA-Z#]+:.*]$""")
        private val wordTag = Regex("""<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>""")

        /** Reads LRC or plain text; null when there is nothing to show. */
        fun parse(text: String): Lyrics? {
            val timed = mutableListOf<LyricLine>()
            val plain = mutableListOf<LyricLine>()
            text.lines().map { it.trim() }.filterNot { infoTag.matches(it) }.forEach { raw ->
                // A repeated line carries several times in front: [00:10.00][01:20.00]text
                val times = mutableListOf<Long>()
                var rest = raw
                while (true) {
                    val tag = timeTag.matchAt(rest, 0) ?: break
                    val (min, sec, fraction) = tag.destructured
                    times += min.toLong() * 60_000 + sec.toLong() * 1000 + fraction.padEnd(3, '0').toLong()
                    rest = rest.substring(tag.value.length).trimStart()
                }
                rest = rest.replace(wordTag, "").trim()
                if (times.isEmpty()) plain += LyricLine(null, rest) else times.forEach { timed += LyricLine(it, rest) }
            }
            val lines = if (timed.isNotEmpty()) {
                timed.sortedBy { it.timeMs }
            } else {
                plain.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() }
            }
            return Lyrics(lines).takeIf { l -> l.lines.any { it.text.isNotEmpty() } }
        }
    }
}
