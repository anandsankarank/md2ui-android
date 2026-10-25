package com.amdui.entity

/**
 * Collapsible disclosure accordion model (`^^^ id [open]`).
 * Conforms 1:1 to the AMDUI specification and Swift/Web two-zone implementations.
 */
data class MarkdownAccordion(
    val id: String,
    val initiallyOpen: Boolean = false,
    val style: Style = Style.Chevron,
    val defaultView: List<MarkdownBlockType> = emptyList(),
    val expandedView: List<MarkdownBlockType> = emptyList()
) {
    // Backwards-compatible accessors
    val isInitiallyExpanded: Boolean get() = initiallyOpen
    val title: String get() {
        val firstHeader = defaultView.filterIsInstance<MarkdownBlockType.Header>().firstOrNull()
        if (firstHeader != null) return firstHeader.text
        val firstPara = defaultView.filterIsInstance<MarkdownBlockType.Paragraph>().firstOrNull()
        if (firstPara != null) return firstPara.text.trim().removeSurrounding("**").trim()
        return id
    }

    enum class Style {
        Chevron,
        ShowMore,
        Custom;

        companion object {
            fun fromString(str: String): Style = when (str.lowercase().trim()) {
                "chevron" -> Chevron
                "showmore" -> ShowMore
                else -> Custom
            }
        }
    }
}
