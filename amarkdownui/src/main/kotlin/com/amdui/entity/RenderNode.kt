package com.amdui.entity

/**
 * RFC §4.3 Platform-Agnostic Render Tree Types.
 */
enum class BlockKind {
    Paragraph, Heading, CodeBlock, Blockquote, List, ListItem, Table, HorizontalRule,
    Group, Input, Action, Conditional, Switch, Accordion, Loop, Media, Chart, Panel, Alert, Footnote
}

enum class StyleTarget {
    Heading1, Heading2, Heading3, Heading4, Heading5, Heading6,
    Body, Code, Blockquote, Table, Card, Alert, Button, Input, Accordion, Panel
}

enum class SpacingKey {
    BlockGap, ParagraphGap, HeadingTop, HeadingBottom, ListItemGap, CardPadding, SectionGap
}

data class RenderNode(
    val id: String,
    val kind: BlockKind,
    val text: String? = null,
    val attributes: Map<String, String> = emptyMap(),
    val styleTarget: StyleTarget = StyleTarget.Body,
    val spacingKey: SpacingKey = SpacingKey.BlockGap,
    val children: List<RenderNode> = emptyList(),
    val block: MarkdownBlockType? = null
) {
    companion object {
        fun fromBlock(block: MarkdownBlockType, index: Int = 0): RenderNode {
            val id = "node_$index"
            return when (block) {
                is MarkdownBlockType.Header -> RenderNode(
                    id = id,
                    kind = BlockKind.Heading,
                    text = block.text,
                    styleTarget = when (block.level) {
                        1 -> StyleTarget.Heading1
                        2 -> StyleTarget.Heading2
                        3 -> StyleTarget.Heading3
                        4 -> StyleTarget.Heading4
                        5 -> StyleTarget.Heading5
                        else -> StyleTarget.Heading6
                    },
                    spacingKey = SpacingKey.HeadingBottom,
                    block = block
                )
                is MarkdownBlockType.Paragraph -> RenderNode(
                    id = id,
                    kind = BlockKind.Paragraph,
                    text = block.text,
                    styleTarget = StyleTarget.Body,
                    spacingKey = SpacingKey.ParagraphGap,
                    block = block
                )
                is MarkdownBlockType.GroupBlock -> RenderNode(
                    id = block.id ?: id,
                    kind = BlockKind.Group,
                    attributes = block.attributes,
                    styleTarget = StyleTarget.Card,
                    spacingKey = SpacingKey.CardPadding,
                    children = block.children.mapIndexed { idx, child -> fromBlock(child, idx) },
                    block = block
                )
                is MarkdownBlockType.InputBlock -> RenderNode(
                    id = block.input.id,
                    kind = BlockKind.Input,
                    attributes = block.input.attributes,
                    styleTarget = StyleTarget.Input,
                    block = block
                )
                is MarkdownBlockType.ActionBlock -> RenderNode(
                    id = block.action.id,
                    kind = BlockKind.Action,
                    text = block.action.label,
                    attributes = block.action.attributes,
                    styleTarget = StyleTarget.Button,
                    block = block
                )
                else -> RenderNode(
                    id = id,
                    kind = BlockKind.Paragraph,
                    block = block
                )
            }
        }
    }
}
