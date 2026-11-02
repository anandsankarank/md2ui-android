package com.amdui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownTag
import com.amdui.style.LocalMarkdownTheme

/**
 * GFM Table composable with column alignments, zebra striping, and cell padding (ADR 015).
 */
@Composable
fun MarkdownTableView(
    headers: List<String>,
    alignments: List<MarkdownTag.TableAlignment>,
    rows: List<List<String>>,
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current
    val scrollState = rememberScrollState()

    val numCols = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    val colWidths = remember(headers, rows) {
        (0 until numCols).map { col ->
            val hLen = headers.getOrNull(col)?.length ?: 0
            val maxRowLen = rows.maxOfOrNull { it.getOrNull(col)?.length ?: 0 } ?: 0
            val charLen = maxOf(hLen, maxRowLen)
            maxOf(110.dp, (charLen * 8.5).dp)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, theme.colors.border, RoundedCornerShape(8.dp))
            .horizontalScroll(scrollState)
    ) {
        Column {
            // Header Row
            Row(
                modifier = Modifier
                    .background(theme.colors.surfaceVariant)
                    .border(1.dp, theme.colors.border)
                    .padding(vertical = 10.dp, horizontal = 12.dp)
            ) {
                headers.forEachIndexed { i, headerText ->
                    val alignment = alignments.getOrNull(i) ?: MarkdownTag.TableAlignment.Left
                    val textAlign = when (alignment) {
                        MarkdownTag.TableAlignment.Center -> TextAlign.Center
                        MarkdownTag.TableAlignment.Right -> TextAlign.End
                        else -> TextAlign.Start
                    }

                    MarkdownTextView(
                        text = headerText,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = textAlign,
                        modifier = Modifier
                            .width(colWidths.getOrElse(i) { 110.dp })
                            .padding(horizontal = 8.dp)
                    )
                }
            }

            // Data Rows
            rows.forEachIndexed { rowIndex, row ->
                val bg = if (rowIndex % 2 == 1) theme.colors.surfaceVariant.copy(alpha = 0.5f) else theme.colors.surface
                Row(
                    modifier = Modifier
                        .background(bg)
                        .padding(vertical = 8.dp, horizontal = 12.dp)
                ) {
                    row.forEachIndexed { colIndex, cellText ->
                        val alignment = alignments.getOrNull(colIndex) ?: MarkdownTag.TableAlignment.Left
                        val textAlign = when (alignment) {
                            MarkdownTag.TableAlignment.Center -> TextAlign.Center
                            MarkdownTag.TableAlignment.Right -> TextAlign.End
                            else -> TextAlign.Start
                        }

                        MarkdownTextView(
                            text = cellText,
                            textAlign = textAlign,
                            modifier = Modifier
                                .width(colWidths.getOrElse(colIndex) { 110.dp })
                                .padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
