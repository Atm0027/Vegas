/**
 * Vegas import: remembers which YouTube Music song each imported track became (or that the user
 * skipped it), so importing again or importing another list with the same songs does not search again
 * and manual corrections stick. Stored as JSON in a file each platform chooses.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class CachedMatch(val candidate: Candidate? = null, val skipped: Boolean = false, val manual: Boolean = false)

@Serializable
private data class CacheFile(val version: Int = 1, val matches: Map<String, CachedMatch> = emptyMap())

class MatchCache(private val file: File?) {
    private val json = Json { ignoreUnknownKeys = true }
    private val matches: MutableMap<String, CachedMatch> =
        runCatching { file?.takeIf { it.isFile }?.readText()?.let { json.decodeFromString<CacheFile>(it).matches.toMutableMap() } }
            .getOrNull() ?: mutableMapOf()

    @Synchronized
    operator fun get(key: String): CachedMatch? = matches[key]

    @Synchronized
    fun put(key: String, match: CachedMatch) {
        matches[key] = match
    }

    @Synchronized
    fun remove(key: String) {
        matches.remove(key)
    }

    /** Writes the cache atomically; a failed write only loses the cache, never the import. */
    @Synchronized
    fun save() {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(json.encodeToString(CacheFile.serializer(), CacheFile(matches = matches.toMap())))
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        }
    }
}
