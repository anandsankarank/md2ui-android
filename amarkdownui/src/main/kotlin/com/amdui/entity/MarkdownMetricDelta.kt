package com.amdui.entity

/**
 * Metric trend and delta indicator model (ADR 016).
 * Parsed from header delta tags such as `### $128,450 {+14.2%}` or `### 1.18% {-0.4% good}`.
 */
data class MarkdownMetricDelta(
    val numeral: String,
    val deltaText: String,
    val arrow: String,
    val polarity: Polarity,
    val period: String? = null,
    val size: String? = null
) {
    enum class Polarity {
        Positive,
        Negative,
        Neutral
    }

    /**
     * TalkBack spoken accessibility label.
     */
    val accessibilityLabel: String
        get() {
            val trend = when (polarity) {
                Polarity.Positive -> "Increased by $deltaText"
                Polarity.Negative -> "Decreased by $deltaText"
                Polarity.Neutral -> "Unchanged at $deltaText"
            }
            return if (!period.isNullOrBlank()) "$trend, $period" else trend
        }

    companion object {
        private val DELTA_REGEX = Regex("""^\{([+\-]?[\d.,%]+[a-zA-Z%]*)(?:\s+([^}]+))?\}$""")
        private val NEUTRAL_ONLY_REGEX = Regex("""^\{neutral(?:\s+([^}]+))?\}$""", RegexOption.IGNORE_CASE)

        fun parse(headerText: String): Pair<String, MarkdownMetricDelta?> {
            val trimmed = headerText.trim()
            val braceStart = trimmed.lastIndexOf('{')
            val braceEnd = trimmed.lastIndexOf('}')
            if (braceStart == -1 || braceEnd != trimmed.length - 1 || braceStart >= braceEnd) {
                return trimmed to null
            }

            val numeral = trimmed.substring(0, braceStart).trim()
            val braceContent = trimmed.substring(braceStart, braceEnd + 1)

            val period = Regex("""period\s*[:=]\s*(?:"([^"]*)"|'([^']*)'|([^\s}]+))""", RegexOption.IGNORE_CASE)
                .find(braceContent)?.let {
                    it.groupValues[1].ifEmpty { it.groupValues[2].ifEmpty { it.groupValues[3] } }
                }

            val size = Regex("""size\s*[:=]\s*(?:"([^"]*)"|'([^']*)'|([^\s}]+))""", RegexOption.IGNORE_CASE)
                .find(braceContent)?.let {
                    it.groupValues[1].ifEmpty { it.groupValues[2].ifEmpty { it.groupValues[3] } }
                }

            // Support bare `{neutral}` (e.g. `### 99.98% {neutral}`)
            if (NEUTRAL_ONLY_REGEX.matches(braceContent)) {
                return numeral to MarkdownMetricDelta(
                    numeral = numeral,
                    deltaText = "0.0%",
                    arrow = "→",
                    polarity = Polarity.Neutral,
                    period = period,
                    size = size
                )
            }

            val match = DELTA_REGEX.matchEntire(braceContent) ?: return trimmed to null

            val rawDelta = match.groupValues[1]
            val modifiers = match.groupValues.getOrNull(2)?.trim()?.split(Regex("""\s+""")) ?: emptyList()

            val isGood = modifiers.any {
                it.equals("good", ignoreCase = true) ||
                    it.equals("invert", ignoreCase = true) ||
                    it.equals("positive", ignoreCase = true)
            }
            val isBad = modifiers.any {
                it.equals("bad", ignoreCase = true) ||
                    it.equals("negative", ignoreCase = true) ||
                    it.equals("destructive", ignoreCase = true)
            }
            val isNeutral = modifiers.any { it.equals("neutral", ignoreCase = true) } || rawDelta == "0.0%" || rawDelta == "0%"

            val polarity = when {
                isNeutral -> Polarity.Neutral
                rawDelta.startsWith("-") -> if (isGood) Polarity.Positive else Polarity.Negative
                rawDelta.startsWith("+") -> if (isBad) Polarity.Negative else Polarity.Positive
                else -> if (isGood) Polarity.Positive else if (isBad) Polarity.Negative else Polarity.Neutral
            }

            // Arrow reflects numeric direction (`+` -> ↑, `-` -> ↓, neutral -> →), independent of sentiment color
            val arrow = when {
                isNeutral -> "→"
                rawDelta.startsWith("-") -> "↓"
                rawDelta.startsWith("+") -> "↑"
                polarity == Polarity.Positive -> "↑"
                polarity == Polarity.Negative -> "↓"
                else -> "→"
            }

            val delta = MarkdownMetricDelta(
                numeral = numeral,
                deltaText = rawDelta,
                arrow = arrow,
                polarity = polarity,
                period = period,
                size = size
            )
            return numeral to delta
        }
    }
}
