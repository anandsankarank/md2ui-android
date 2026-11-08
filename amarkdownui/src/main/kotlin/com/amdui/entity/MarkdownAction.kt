package com.amdui.entity

/**
 * Action button, link and event trigger model (ADR 010, ADR 014, ADR 015).
 */
data class MarkdownAction(
    val id: String,
    val label: String,
    val trigger: Trigger? = null,
    val style: Style = Style.Primary,
    val attributes: Map<String, String> = emptyMap(),
    val referencedPanelId: String? = null,
    val submittedValues: Map<String, MarkdownVariable>? = null
) {
    sealed class Style {
        object Primary : Style()
        object Secondary : Style()
        object Ghost : Style()
        object Destructive : Style()
        object Plain : Style()
        object Processing : Style()
        object Chevron : Style()
        data class Custom(val name: String, val attributes: Map<String, String> = emptyMap()) : Style()

        companion object {
            fun fromString(str: String, attributes: Map<String, String> = emptyMap()): Style = when (str.trim().lowercase()) {
                "primary" -> Primary
                "secondary" -> Secondary
                "ghost" -> Ghost
                "destructive" -> Destructive
                "plain" -> Plain
                "processing" -> Processing
                "chevron", "list", "navigation", "cell", "tableview", "tableviewcell" -> Chevron
                else -> Custom(str.trim(), attributes)
            }
        }
    }

    sealed class Trigger {
        data class Action(val payload: String) : Trigger()
        data class OpenPanel(val panelId: String) : Trigger()
        data class Set(val key: String, val value: String) : Trigger()
        data class Toggle(val key: String) : Trigger()
        data class Clear(val key: String) : Trigger()
        data class Submit(val formId: String, val arguments: List<String>) : Trigger()
        data class InsertItem(val arrayKey: String, val payload: String) : Trigger()
        data class RemoveItem(val arrayKey: String, val match: String) : Trigger()
        data class OpenUrl(val url: String) : Trigger()
        data class Composite(val triggers: List<Trigger>) : Trigger()
        object Dismiss : Trigger()

        companion object {
            fun parse(raw: String): Trigger? {
                var trimmed = raw.trim()
                if (trimmed.startsWith("<") && trimmed.endsWith(">")) {
                    trimmed = trimmed.substring(1, trimmed.length - 1).trim()
                }
                if (trimmed.startsWith("action:")) {
                    trimmed = trimmed.substring(7).trim()
                }
                if (trimmed.isEmpty()) return null

                if (trimmed.contains(';')) {
                    val sub = trimmed.split(';').mapNotNull { parse(it.trim()) }
                    if (sub.size == 1) return sub[0]
                    if (sub.isNotEmpty()) return Composite(sub)
                }

                val lower = trimmed.lowercase()

                if (lower.startsWith("insert:") || lower.startsWith("push:")) {
                    val prefixLen = if (lower.startsWith("insert:")) 7 else 5
                    val pair = trimmed.substring(prefixLen).trim()
                    val eq = pair.indexOf('=')
                    if (eq != -1) {
                        val arrayKey = pair.substring(0, eq).trim()
                        val payload = pair.substring(eq + 1).trim()
                        if (arrayKey.isNotEmpty() && payload.isNotEmpty()) {
                            return InsertItem(arrayKey, payload)
                        }
                    }
                }

                if (lower.startsWith("delete:") || lower.startsWith("remove:")) {
                    val rem = trimmed.substring(7).trim()
                    val bracketOpen = rem.indexOf('[')
                    val bracketClose = rem.lastIndexOf(']')
                    if (bracketOpen != -1 && bracketClose > bracketOpen) {
                        val arrayKey = rem.substring(0, bracketOpen).trim()
                        val match = rem.substring(bracketOpen + 1, bracketClose).trim()
                        if (arrayKey.isNotEmpty()) {
                            return RemoveItem(arrayKey, match)
                        }
                    }
                    val eq = rem.indexOf('=')
                    if (eq != -1) {
                        val arrayKey = rem.substring(0, eq).trim()
                        val match = rem.substring(eq + 1).trim()
                        if (arrayKey.isNotEmpty()) {
                            return RemoveItem(arrayKey, match)
                        }
                    }
                }

                return when {
                    lower.startsWith("open-url:") -> {
                        val url = trimmed.substring(9).trim()
                        OpenUrl(url)
                    }
                    lower.startsWith("url:") -> {
                        val url = trimmed.substring(4).trim()
                        OpenUrl(url)
                    }
                    lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") || lower.startsWith("tel:") -> {
                        OpenUrl(trimmed)
                    }
                    lower.startsWith("open-panel:") -> {
                        val id = trimmed.substring(11).trim().trimStart('/')
                        OpenPanel(id)
                    }
                    lower.startsWith("panel:") -> {
                        val id = trimmed.substring(6).trim().trimStart('/')
                        OpenPanel(id)
                    }
                    trimmed.startsWith("set:") -> {
                        val body = trimmed.substringAfter("set:").trim()
                        val equalsIndex = body.indexOf('=')
                        if (equalsIndex != -1) {
                            val key = body.substring(0, equalsIndex).trim()
                            val value = body.substring(equalsIndex + 1).trim()
                            Set(key, value)
                        } else null
                    }
                    trimmed.startsWith("toggle:") -> Toggle(trimmed.substringAfter("toggle:").trim())
                    trimmed.startsWith("clear:") -> Clear(trimmed.substringAfter("clear:").trim())
                    trimmed.startsWith("submit:") -> {
                        val body = trimmed.substringAfter("submit:").trim()
                        val parenStart = body.indexOf('(')
                        val parenEnd = body.lastIndexOf(')')
                        if (parenStart != -1 && parenEnd > parenStart) {
                            val formId = body.substring(0, parenStart).trim()
                            val args = body.substring(parenStart + 1, parenEnd)
                                .split(',')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            Submit(formId, args)
                        } else {
                            Submit(body, emptyList())
                        }
                    }
                    lower == "dismiss" || lower == "close" -> Dismiss
                    else -> Action(trimmed)
                }
            }

            fun findOpenPanel(trigger: Trigger?): OpenPanel? = when (trigger) {
                is OpenPanel -> trigger
                is Composite -> trigger.triggers.firstNotNullOfOrNull { findOpenPanel(it) }
                else -> null
            }

            fun findAllOpenPanels(trigger: Trigger?): List<OpenPanel> = when (trigger) {
                is OpenPanel -> listOf(trigger)
                is Composite -> trigger.triggers.flatMap { findAllOpenPanels(it) }
                else -> emptyList()
            }

            fun findAllOpenUrls(trigger: Trigger?): List<OpenUrl> = when (trigger) {
                is OpenUrl -> listOf(trigger)
                is Composite -> trigger.triggers.flatMap { findAllOpenUrls(it) }
                else -> emptyList()
            }

            fun findAllSubmits(trigger: Trigger?): List<Submit> = when (trigger) {
                is Submit -> listOf(trigger)
                is Composite -> trigger.triggers.flatMap { findAllSubmits(it) }
                else -> emptyList()
            }

            fun findAllActions(trigger: Trigger?): List<Action> = when (trigger) {
                is Action -> listOf(trigger)
                is Composite -> trigger.triggers.flatMap { findAllActions(it) }
                else -> emptyList()
            }

            fun isDismiss(trigger: Trigger?): Boolean = when (trigger) {
                is Dismiss -> true
                is Composite -> trigger.triggers.any { isDismiss(it) }
                else -> false
            }
        }
    }
}

data class MarkdownActionCellModel(
    val icon: String? = null,
    val title: String,
    val subtitle: String? = null
)

fun MarkdownAction.toCellModel(resolvedLabel: String): MarkdownActionCellModel {
    val explicitIcon = attributes["icon"]
    val explicitSubtitle = attributes["subtitle"] ?: attributes["detail"] ?: attributes["desc"]

    var text = resolvedLabel.trim()
    var detectedIcon: String? = explicitIcon

    // Detect leading emoji if no explicit icon
    if (detectedIcon == null && text.isNotEmpty()) {
        val firstCodePoint = text.codePointAt(0)
        val charCount = Character.charCount(firstCodePoint)
        val type = Character.getType(firstCodePoint)
        val isEmoji = type == Character.SURROGATE.toInt() ||
                type == Character.OTHER_SYMBOL.toInt() ||
                (firstCodePoint in 0x1F300..0x1F9FF) ||
                (firstCodePoint in 0x2600..0x27BF)
        if (isEmoji) {
            detectedIcon = text.substring(0, charCount)
            text = text.substring(charCount).trim()
        }
    }

    var detectedTitle = text
    var detectedSubtitle = explicitSubtitle

    if (detectedSubtitle == null) {
        val separators = listOf("\n", " — ", " – ", " -- ", " - ", " | ")
        for (sep in separators) {
            val idx = text.indexOf(sep)
            if (idx != -1) {
                detectedTitle = text.substring(0, idx).trim()
                val sub = text.substring(idx + sep.length).trim()
                if (sub.isNotEmpty()) {
                    detectedSubtitle = sub
                }
                break
            }
        }
    }

    if (detectedTitle.startsWith("**") && detectedTitle.endsWith("**") && detectedTitle.length >= 4) {
        detectedTitle = detectedTitle.substring(2, detectedTitle.length - 2).trim()
    }

    return MarkdownActionCellModel(
        icon = detectedIcon,
        title = detectedTitle,
        subtitle = detectedSubtitle
    )
}
