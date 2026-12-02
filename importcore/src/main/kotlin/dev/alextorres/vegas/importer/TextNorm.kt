/**
 * Vegas import: text normalisation for comparing titles and artists across platforms. Same rules as
 * the phone's duplicate check (lower case, no accents, no bracketed tags, no "feat.").
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

import java.text.Normalizer

object TextNorm {
    private val DIACRITICS = Regex("""\p{Mn}+""")
    private val BRACKETED = Regex("""\([^)]*\)|\[[^]]*]""")
    private val FEATURING = Regex("""\s(feat\.?|ft\.?|featuring)\s.*$""")
    private val DASH_SUFFIX = Regex("""\s-\s.*$""")
    private val PUNCTUATION = Regex("""[^\p{L}\p{N}\s]""")
    private val SPACES = Regex("""\s+""")

    /** Words that mark a different recording of a song; a match must agree on them. */
    val VERSION_MARKS = listOf(
        "live", "en vivo", "en directo", "remix", "acoustic", "acustico", "instrumental", "karaoke",
        "sped up", "slowed", "nightcore", "cover", "demo", "8d",
    )

    fun plain(text: String): String =
        DIACRITICS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

    /** Comparable form: plain, without bracketed tags, featuring credits or punctuation. */
    fun normalize(text: String): String {
        val noTags = BRACKETED.replace(plain(text), " ")
        val noFeat = FEATURING.replace(" $noTags ", " ")
        return SPACES.replace(PUNCTUATION.replace(noFeat, " "), " ").trim()
    }

    /** Title without bracketed tags or a " - Remastered 2011" style suffix, for a second search. */
    fun cleanTitle(title: String): String =
        SPACES.replace(DASH_SUFFIX.replace(BRACKETED.replace(title, " "), ""), " ").trim().ifEmpty { title }

    fun versionMarks(text: String): Set<String> {
        val p = " " + SPACES.replace(PUNCTUATION.replace(plain(text), " "), " ").trim() + " "
        return VERSION_MARKS.filterTo(HashSet()) { " $it " in p }
    }

    fun tokens(text: String): Set<String> = normalize(text).split(' ').filterTo(HashSet()) { it.isNotEmpty() }
}
