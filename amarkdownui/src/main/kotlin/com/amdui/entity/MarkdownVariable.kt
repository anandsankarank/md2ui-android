package com.amdui.entity

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Recursive state variable representing primitive values, JSON objects, and arrays.
 * Conforms to the A-MDUI specification and provides automatic dot-notation flattening.
 */
sealed class MarkdownVariable {
    data class StringVal(val value: String) : MarkdownVariable()
    data class NumberVal(val value: Double) : MarkdownVariable()
    data class BoolVal(val value: Boolean) : MarkdownVariable()
    data class DateVal(val timestampMs: Long) : MarkdownVariable()
    data class ObjectVal(val properties: Map<String, MarkdownVariable>) : MarkdownVariable()
    data class ArrayVal(val items: List<MarkdownVariable>) : MarkdownVariable()

    fun asString(): String = when (this) {
        is StringVal -> value
        is NumberVal -> if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
        is BoolVal -> value.toString()
        is DateVal -> formatDate(timestampMs)
        is ObjectVal -> properties.toString()
        is ArrayVal -> items.joinToString(", ") { it.asString() }
    }

    /**
     * Value used when substituting into plain-string templates (e.g. loop expansion,
     * URL templates). Arrays are formatted as "[a,b]" so that the result can be parsed
     * by the rule expression engine as an inSet value set, matching Swift implementation.
     */
    fun interpolationValue(): String = when (this) {
        is ArrayVal -> "[" + items.joinToString(",") { it.interpolationValue() } + "]"
        else -> asString()
    }

    fun asNumber(): Double? = when (this) {
        is NumberVal -> value
        is StringVal -> value.toDoubleOrNull()
        is BoolVal -> if (value) 1.0 else 0.0
        is DateVal -> timestampMs.toDouble()
        else -> null
    }

    fun asBoolean(): Boolean = when (this) {
        is BoolVal -> value
        is StringVal -> value.equals("true", ignoreCase = true) || value == "1"
        is NumberVal -> value != 0.0
        is ArrayVal -> items.isNotEmpty()
        is ObjectVal -> properties.isNotEmpty()
        is DateVal -> true
    }

    /**
     * Flattens nested [ObjectVal] structures into dot-notation keys (e.g. "user.profile.name")
     * for direct interpolation {{key}} and rule evaluation.
     */
    fun flatten(prefix: String = ""): Map<String, MarkdownVariable> {
        val result = mutableMapOf<String, MarkdownVariable>()
        when (this) {
            is ObjectVal -> {
                for ((key, value) in properties) {
                    val fullKey = if (prefix.isEmpty()) key else "$prefix.$key"
                    result[fullKey] = value
                    result.putAll(value.flatten(fullKey))
                }
            }
            is ArrayVal -> {
                if (prefix.isNotEmpty()) {
                    result["$prefix.length"] = NumberVal(items.size.toDouble())
                    result["$prefix.count"] = NumberVal(items.size.toDouble())
                }
                items.forEachIndexed { index, item ->
                    val fullKey = if (prefix.isEmpty()) "[$index]" else "$prefix[$index]"
                    result[fullKey] = item
                    result.putAll(item.flatten(fullKey))
                }
            }
            else -> {
                if (prefix.isNotEmpty()) {
                    result[prefix] = this
                }
            }
        }
        return result
    }

    /**
     * Converts an ArrayVal or ObjectVal into loop-record format.
     * Mirrors Swift LoopHandler.asLoopRecords().
     */
    fun asLoopRecords(): List<Map<String, MarkdownVariable>> = when (this) {
        is ArrayVal -> items.map { item ->
            if (item is ObjectVal) {
                item.flatten()
            } else {
                mapOf("" to item, "value" to item)
            }
        }
        is ObjectVal -> listOf(flatten())
        else -> emptyList()
    }

    companion object {
        fun from(any: Any?): MarkdownVariable = when (any) {
            null -> StringVal("")
            is MarkdownVariable -> any
            is String -> parseDateOrString(any)
            is Number -> NumberVal(any.toDouble())
            is Boolean -> BoolVal(any)
            is Date -> DateVal(any.time)
            is Map<*, *> -> ObjectVal(any.entries.associate { (k, v) -> k.toString() to from(v) })
            is Iterable<*> -> ArrayVal(any.map { from(it) })
            is Array<*> -> ArrayVal(any.map { from(it) })
            else -> StringVal(any.toString())
        }

        private val isoFormats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd",
            "yyyy/MM/dd"
        )

        fun parseDate(text: String): Date? {
            val trimmed = text.trim()
            if (trimmed.length < 10) return null
            for (format in isoFormats) {
                try {
                    val sdf = SimpleDateFormat(format, Locale.US).apply {
                        timeZone = if (format.contains("Z") || format.contains("X")) {
                            TimeZone.getTimeZone("UTC")
                        } else {
                            TimeZone.getDefault()
                        }
                        isLenient = false
                    }
                    val date = sdf.parse(trimmed)
                    if (date != null) return date
                } catch (_: Exception) {}
            }
            return null
        }

        fun parseDateOrString(text: String): MarkdownVariable {
            val clean = if ((text.startsWith("\"") && text.endsWith("\"")) || (text.startsWith("'") && text.endsWith("'"))) {
                if (text.length >= 2) text.substring(1, text.length - 1) else text
            } else {
                text
            }
            // Only attempt date parse if format looks like an ISO/slash date
            if (clean.length >= 10 && (clean.contains('-') || clean.contains('/')) && (clean.length == 10 || clean.contains('T'))) {
                val parsed = parseDate(clean)
                if (parsed != null) return DateVal(parsed.time)
            }
            return StringVal(clean)
        }

        fun formatDate(timestampMs: Long, format: String = "yyyy-MM-dd"): String {
            val sdf = SimpleDateFormat(format, Locale.getDefault())
            return sdf.format(Date(timestampMs))
        }
    }
}
