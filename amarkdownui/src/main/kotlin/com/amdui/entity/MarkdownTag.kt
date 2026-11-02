package com.amdui.entity

/**
 * Streaming SAX events emitted by MarkdownSAXParser.
 */
sealed class MarkdownTag {
    data class Header(
        val level: Int,
        val text: String,
        val metric: MarkdownMetricDelta? = null
    ) : MarkdownTag()

    object Paragraph : MarkdownTag()

    data class Group(
        val layout: MarkdownGroup.Layout,
        val style: MarkdownGroup.Style,
        val id: String? = null,
        val attributes: Map<String, String> = emptyMap()
    ) : MarkdownTag() {
        val bgImage: String? get() = attributes["bg-image"] ?: attributes["bgImage"] ?: attributes["bg_image"]
    }

    data class Action(val action: MarkdownAction) : MarkdownTag()

    data class Input(val input: MarkdownInput) : MarkdownTag()

    data class Accordion(
        val id: String,
        val initiallyOpen: Boolean = false,
        val style: MarkdownAccordion.Style = MarkdownAccordion.Style.Chevron,
        val title: String = ""
    ) : MarkdownTag()

    data class AccordionExpanded(val id: String) : MarkdownTag()

    data class Conditional(val condition: String) : MarkdownTag()
    object ConditionalElse : MarkdownTag()
    data class ConditionalCase(
        val value: String,
        val transitionDelay: Double? = null,
        val transitionTarget: String? = null,
        val announcement: String? = null
    ) : MarkdownTag()
    object ConditionalDefault : MarkdownTag()

    data class Media(val media: MarkdownMedia) : MarkdownTag()

    data class CodeBlock(val language: String?, val code: String) : MarkdownTag()

    object Blockquote : MarkdownTag()

    data class ListTag(val isOrdered: Boolean, val depth: Int = 0) : MarkdownTag()

    data class ListItem(val number: Int? = null) : MarkdownTag()

    data class Table(
        val headers: List<String>,
        val alignments: List<TableAlignment>
    ) : MarkdownTag()

    data class TableRow(val cells: List<String>) : MarkdownTag()

    data class Divider(val isFullBleed: Boolean = false) : MarkdownTag()

    data class Panel(
        val id: String,
        val title: String,
        val displayMode: String = "sheet"
    ) : MarkdownTag()

    data class Loop(
        val dataset: String,
        val alias: String
    ) : MarkdownTag()

    data class Image(
        val url: String,
        val alt: String,
        val title: String? = null,
        val width: Double? = null,
        val height: Double? = null,
        val shape: String = "rounded"
    ) : MarkdownTag()

    enum class TableAlignment {
        Left,
        Center,
        Right
    }
}
