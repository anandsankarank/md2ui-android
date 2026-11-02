package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownTag
import java.util.ArrayDeque

/**
 * Consumes streaming SAX events and constructs the immutable [MarkdownBlockType] hierarchy.
 */
class MarkdownUIAccumulator : MarkdownSAXParserListener {

    private val rootBlocks = mutableListOf<MarkdownBlockType>()
    private val blockStack = ArrayDeque<AccumulatorNode>()

    private sealed class AccumulatorNode {
        abstract val children: MutableList<MarkdownBlockType>

        data class GroupNode(
            val tag: MarkdownTag.Group,
            override val children: MutableList<MarkdownBlockType> = mutableListOf()
        ) : AccumulatorNode()

        data class AccordionNode(
            val tag: MarkdownTag.Accordion,
            var inExpanded: Boolean = false,
            val defaultBlocks: MutableList<MarkdownBlockType> = mutableListOf(),
            val expandedBlocks: MutableList<MarkdownBlockType> = mutableListOf()
        ) : AccumulatorNode() {
            override val children: MutableList<MarkdownBlockType>
                get() = if (inExpanded) expandedBlocks else defaultBlocks
        }

        data class ConditionalNode(
            val tag: MarkdownTag.Conditional,
            val isSwitch: Boolean = tag.condition.trim().lowercase().startsWith("switch "),
            var inElse: Boolean = false,
            val trueChildren: MutableList<MarkdownBlockType> = mutableListOf(),
            val elseChildren: MutableList<MarkdownBlockType> = mutableListOf(),
            val branches: MutableList<MarkdownBlockType.CaseBranch> = mutableListOf(),
            var currentBranchChildren: MutableList<MarkdownBlockType>? = null,
            val defaultChildren: MutableList<MarkdownBlockType> = mutableListOf(),
            var inDefault: Boolean = false
        ) : AccumulatorNode() {
            override val children: MutableList<MarkdownBlockType>
                get() = when {
                    isSwitch && inDefault -> defaultChildren
                    isSwitch && currentBranchChildren != null -> currentBranchChildren!!
                    inElse -> elseChildren
                    else -> trueChildren
                }
        }

        data class LoopNode(
            val tag: MarkdownTag.Loop,
            override val children: MutableList<MarkdownBlockType> = mutableListOf()
        ) : AccumulatorNode()

        data class ListNode(
            val tag: MarkdownTag.ListTag,
            val items: MutableList<MarkdownBlockType.ListItemBlock> = mutableListOf()
        ) : AccumulatorNode() {
            override val children: MutableList<MarkdownBlockType> = mutableListOf()
        }

        data class ListItemNode(
            val tag: MarkdownTag.ListItem,
            override val children: MutableList<MarkdownBlockType> = mutableListOf()
        ) : AccumulatorNode()

        data class TableNode(
            val tag: MarkdownTag.Table,
            val rows: MutableList<List<String>> = mutableListOf()
        ) : AccumulatorNode() {
            override val children: MutableList<MarkdownBlockType> = mutableListOf()
        }

        data class BlockquoteNode(
            override val children: MutableList<MarkdownBlockType> = mutableListOf()
        ) : AccumulatorNode()
    }

    override fun onStartElement(tag: MarkdownTag, lineNumber: Int) {
        when (tag) {
            is MarkdownTag.Group -> blockStack.push(AccumulatorNode.GroupNode(tag))
            is MarkdownTag.Accordion -> blockStack.push(AccumulatorNode.AccordionNode(tag))
            is MarkdownTag.AccordionExpanded -> {
                val current = blockStack.peek()
                if (current is AccumulatorNode.AccordionNode) {
                    current.inExpanded = true
                }
            }
            is MarkdownTag.Conditional -> blockStack.push(AccumulatorNode.ConditionalNode(tag))
            MarkdownTag.ConditionalElse -> {
                val current = blockStack.peek()
                if (current is AccumulatorNode.ConditionalNode) {
                    current.inElse = true
                }
            }
            is MarkdownTag.ConditionalCase -> {
                val current = blockStack.peek()
                if (current is AccumulatorNode.ConditionalNode) {
                    current.inDefault = false
                    val branchChildren = mutableListOf<MarkdownBlockType>()
                    current.currentBranchChildren = branchChildren
                    current.branches.add(
                        MarkdownBlockType.CaseBranch(
                            caseValue = tag.value,
                            transitionDelay = tag.transitionDelay,
                            transitionTarget = tag.transitionTarget,
                            announcement = tag.announcement,
                            children = branchChildren
                        )
                    )
                }
            }
            MarkdownTag.ConditionalDefault -> {
                val current = blockStack.peek()
                if (current is AccumulatorNode.ConditionalNode) {
                    current.inDefault = true
                    current.currentBranchChildren = null
                }
            }
            is MarkdownTag.Media -> appendBlock(MarkdownBlockType.MediaBlock(tag.media))
            is MarkdownTag.Loop -> blockStack.push(AccumulatorNode.LoopNode(tag))
            is MarkdownTag.ListTag -> blockStack.push(AccumulatorNode.ListNode(tag))
            is MarkdownTag.ListItem -> blockStack.push(AccumulatorNode.ListItemNode(tag))
            is MarkdownTag.Table -> blockStack.push(AccumulatorNode.TableNode(tag))
            is MarkdownTag.Blockquote -> blockStack.push(AccumulatorNode.BlockquoteNode())

            is MarkdownTag.Header -> appendBlock(MarkdownBlockType.Header(tag.level, tag.text, tag.metric))
            is MarkdownTag.Action -> appendBlock(MarkdownBlockType.ActionBlock(tag.action))
            is MarkdownTag.Input -> appendBlock(MarkdownBlockType.InputBlock(tag.input))
            is MarkdownTag.CodeBlock -> appendBlock(MarkdownBlockType.CodeBlock(tag.language, tag.code))
            is MarkdownTag.Divider -> appendBlock(MarkdownBlockType.DividerBlock(tag.isFullBleed))
            is MarkdownTag.Image -> appendBlock(
                MarkdownBlockType.ImageBlock(
                    url = tag.url,
                    alt = tag.alt,
                    title = tag.title,
                    width = tag.width,
                    height = tag.height,
                    shape = tag.shape
                )
            )
            is MarkdownTag.TableRow -> {
                val current = blockStack.peek()
                if (current is AccumulatorNode.TableNode) {
                    current.rows.add(tag.cells)
                }
            }
            else -> {}
        }
    }

    override fun onCharacters(text: String, lineNumber: Int) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        appendBlock(MarkdownBlockType.Paragraph(text))
    }

    override fun onEndElement(tag: MarkdownTag, lineNumber: Int) {
        if (blockStack.isEmpty()) return

        when (val top = blockStack.peek()) {
            is AccumulatorNode.GroupNode -> {
                if (tag is MarkdownTag.Group) {
                    blockStack.pop()
                    val block = MarkdownBlockType.GroupBlock(
                        layout = top.tag.layout,
                        style = top.tag.style,
                        id = top.tag.id,
                        attributes = top.tag.attributes,
                        children = top.children
                    )
                    appendBlock(block)
                }
            }
            is AccumulatorNode.AccordionNode -> {
                if (tag is MarkdownTag.Accordion) {
                    blockStack.pop()
                    val defaultBlocks = if (top.defaultBlocks.isEmpty() && top.tag.title.isNotEmpty()) {
                        listOf(MarkdownBlockType.Paragraph(top.tag.title))
                    } else {
                        top.defaultBlocks
                    }
                    val accordion = com.amdui.entity.MarkdownAccordion(
                        id = top.tag.id,
                        initiallyOpen = top.tag.initiallyOpen,
                        style = top.tag.style,
                        defaultView = defaultBlocks,
                        expandedView = top.expandedBlocks
                    )
                    val block = MarkdownBlockType.AccordionBlock(
                        accordion = accordion,
                        children = top.expandedBlocks
                    )
                    appendBlock(block)
                }
            }
            is AccumulatorNode.ConditionalNode -> {
                if (tag is MarkdownTag.Conditional) {
                    blockStack.pop()
                    if (top.isSwitch) {
                        val varName = top.tag.condition.trim().substring(7).trim()
                        val block = MarkdownBlockType.SwitchBlock(
                            variable = varName,
                            branches = top.branches,
                            defaultChildren = top.defaultChildren
                        )
                        appendBlock(block)
                    } else {
                        val block = MarkdownBlockType.ConditionalBlock(
                            condition = top.tag.condition,
                            trueChildren = top.trueChildren,
                            elseChildren = top.elseChildren
                        )
                        appendBlock(block)
                    }
                }
            }
            is AccumulatorNode.LoopNode -> {
                if (tag is MarkdownTag.Loop) {
                    blockStack.pop()
                    val block = MarkdownBlockType.LoopBlock(
                        dataset = top.tag.dataset,
                        alias = top.tag.alias,
                        templateChildren = top.children
                    )
                    appendBlock(block)
                }
            }
            is AccumulatorNode.ListItemNode -> {
                if (tag is MarkdownTag.ListItem) {
                    blockStack.pop()
                    val item = MarkdownBlockType.ListItemBlock(top.tag.number, top.children)
                    val parent = blockStack.peek()
                    if (parent is AccumulatorNode.ListNode) {
                        parent.items.add(item)
                    } else {
                        appendBlock(item)
                    }
                }
            }
            is AccumulatorNode.ListNode -> {
                if (tag is MarkdownTag.ListTag) {
                    blockStack.pop()
                    val block = MarkdownBlockType.ListBlock(top.tag.isOrdered, top.items)
                    appendBlock(block)
                }
            }
            is AccumulatorNode.TableNode -> {
                if (tag is MarkdownTag.Table) {
                    blockStack.pop()
                    val block = MarkdownBlockType.TableBlock(
                        headers = top.tag.headers,
                        alignments = top.tag.alignments,
                        rows = top.rows
                    )
                    appendBlock(block)
                }
            }
            is AccumulatorNode.BlockquoteNode -> {
                if (tag is MarkdownTag.Blockquote) {
                    blockStack.pop()
                    val block = MarkdownBlockType.BlockquoteBlock(top.children)
                    appendBlock(block)
                }
            }
            else -> {}
        }
    }

    private fun appendBlock(block: MarkdownBlockType) {
        if (blockStack.isEmpty()) {
            rootBlocks.add(block)
        } else {
            blockStack.peek()?.children?.add(block)
        }
    }

    fun getResult(): List<MarkdownBlockType> = rootBlocks.toList()
}
