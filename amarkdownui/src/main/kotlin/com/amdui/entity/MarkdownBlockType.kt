package com.amdui.entity

/**
 * Structured intermediate representation of MarkdownUI blocks after accumulation.
 */
sealed class MarkdownBlockType {
    data class Header(
        val level: Int,
        val text: String,
        val metric: MarkdownMetricDelta? = null
    ) : MarkdownBlockType()

    data class Paragraph(
        val text: String
    ) : MarkdownBlockType()

    data class GroupBlock(
        val layout: MarkdownGroup.Layout,
        val style: MarkdownGroup.Style,
        val id: String? = null,
        val attributes: Map<String, String> = emptyMap(),
        val children: List<MarkdownBlockType> = emptyList()
    ) : MarkdownBlockType() {
        val bgImage: String? get() = attributes["bg-image"] ?: attributes["bgImage"] ?: attributes["bg_image"]
    }

    data class ActionBlock(
        val action: MarkdownAction
    ) : MarkdownBlockType()

    data class InputBlock(
        val input: MarkdownInput
    ) : MarkdownBlockType()

    data class AccordionBlock(
        val accordion: MarkdownAccordion,
        val children: List<MarkdownBlockType> = accordion.expandedView
    ) : MarkdownBlockType()

    data class ConditionalBlock(
        val condition: String,
        val trueChildren: List<MarkdownBlockType> = emptyList(),
        val elseChildren: List<MarkdownBlockType> = emptyList(),
        val announcement: String? = null
    ) : MarkdownBlockType()

    data class SwitchBlock(
        val variable: String,
        val branches: List<CaseBranch>,
        val defaultChildren: List<MarkdownBlockType> = emptyList()
    ) : MarkdownBlockType()

    data class CaseBranch(
        val caseValue: String,
        val transitionDelay: Double? = null,
        val transitionTarget: String? = null,
        val announcement: String? = null,
        val children: List<MarkdownBlockType> = emptyList()
    )

    data class MediaBlock(
        val media: MarkdownMedia
    ) : MarkdownBlockType()

    data class CodeBlock(
        val language: String?,
        val code: String
    ) : MarkdownBlockType()

    data class BlockquoteBlock(
        val children: List<MarkdownBlockType>
    ) : MarkdownBlockType()

    data class ListBlock(
        val isOrdered: Boolean,
        val items: List<ListItemBlock>
    ) : MarkdownBlockType()

    data class ListItemBlock(
        val number: Int?,
        val content: List<MarkdownBlockType>
    ) : MarkdownBlockType()

    data class TableBlock(
        val headers: List<String>,
        val alignments: List<MarkdownTag.TableAlignment>,
        val rows: List<List<String>>
    ) : MarkdownBlockType()

    data class DividerBlock(
        val isFullBleed: Boolean
    ) : MarkdownBlockType()

    data class LoopBlock(
        val dataset: String,
        val alias: String,
        val templateChildren: List<MarkdownBlockType>
    ) : MarkdownBlockType()

    data class ImageBlock(
        val url: String,
        val alt: String,
        val title: String? = null,
        val width: Double? = null,
        val height: Double? = null,
        val shape: String = "rounded"
    ) : MarkdownBlockType()
}
