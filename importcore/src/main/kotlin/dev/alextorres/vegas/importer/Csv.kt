/**
 * Vegas import: a small RFC 4180 CSV reader (quoted fields, doubled quotes, line breaks inside
 * quotes, UTF-8 BOM). The separator (comma, semicolon or tab) is taken from the header line.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.importer

object Csv {
    fun parse(text: String): List<List<String>> {
        val body = text.removePrefix("﻿")
        val separator = detectSeparator(body)
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        fun endField() {
            row += field.toString()
            field.clear()
        }
        fun endRow() {
            endField()
            if (row.any { it.isNotBlank() }) rows += row.toList()
            row.clear()
        }
        while (i < body.length) {
            val c = body[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < body.length && body[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        quoted = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> if (field.isBlank()) { field.clear(); quoted = true } else field.append(c)
                    separator -> endField()
                    '\r' -> {
                        endRow()
                        if (i + 1 < body.length && body[i + 1] == '\n') i++
                    }
                    '\n' -> endRow()
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private fun detectSeparator(text: String): Char {
        val header = text.lineSequence().firstOrNull().orEmpty()
        var quoted = false
        val counts = mutableMapOf(',' to 0, ';' to 0, '\t' to 0)
        header.forEach { c ->
            if (c == '"') quoted = !quoted else if (!quoted && c in counts) counts[c] = counts.getValue(c) + 1
        }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }
}
