package com.amdui.style

/**
 * Structured container representing the raw inner body content declared inside a custom element (ADR 017).
 * Provides zero-boilerplate accessors for raw text, lines, key-values, and delimited tables.
 */
data class MarkdownCustomBody(
    val raw: String = ""
) {
    val isEmpty: Boolean
        get() = raw.trim().isEmpty()

    val lines: List<String>
        get() = raw.lines()

    val trimmedLines: List<String>
        get() = lines
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }

    val keyValues: Map<String, String>
        get() {
            val dict = mutableMapOf<String, String>()
            for (line in trimmedLines) {
                val colon = line.indexOf(':')
                if (colon != -1) {
                    val k = line.substring(0, colon).trim()
                    val v = line.substring(colon + 1).trim()
                    if (k.isNotEmpty()) {
                        dict[k] = v
                    }
                }
            }
            return dict
        }

    fun table(delimiter: Char = ','): List<List<String>> {
        return trimmedLines.map { line ->
            line.split(delimiter).map { it.trim() }
        }
    }
}
