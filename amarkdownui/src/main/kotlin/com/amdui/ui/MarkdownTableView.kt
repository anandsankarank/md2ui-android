package com.amdui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
 * GFM Table composable with responsive column distribution fitting within the screen layout (ADR 015).
 */
@Composable
fun MarkdownTableView(
    headers: List<String>,
    alignments: List<MarkdownTag.TableAlignment>,
    rows: List<List<String>>,
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current
    val numCols = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (numCols == 0) return

    val columnWeights = remember(headers, rows, numCols) {
        (0 until numCols).map { col ->
            val hLen = headers.getOrNull(col)?.length ?: 0
            val maxRowLen = rows.maxOfOrNull { it.getOrNull(col)?.length ?: 0 } ?: 0
            val charLen = maxOf(hLen, maxRowLen)
            1.0f + (charLen.coerceIn(0, 40) / 20.0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, theme.colors.border, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.colors.surfaceVariant)
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until numCols) {
                    val headerText = headers.getOrNull(i) ?: ""
                    val weight = columnWeights.getOrElse(i) { 1.0f }
                    val alignment = alignments.getOrNull(i) ?: MarkdownTag.TableAlignment.Left
                    val textAlign = when (alignment) {
                        MarkdownTag.TableAlignment.Center -> TextAlign.Center
                        MarkdownTag.TableAlignment.Right -> TextAlign.End
                        else -> TextAlign.Start
                    }

                    MarkdownTextView(
                        text = headerText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        textAlign = textAlign,
                        modifier = Modifier
                            .weight(weight, fill = true)
                            .padding(horizontal = 6.dp)
                    )
                }
            }

            HorizontalDivider(color = theme.colors.border, thickness = 1.dp)

            // Data Rows
            rows.forEachIndexed { rowIndex, row ->
                val bg = if (rowIndex % 2 == 1) theme.colors.surfaceVariant.copy(alpha = 0.45f) else theme.colors.surface
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(vertical = 9.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (colIndex in 0 until numCols) {
                        val cellText = row.getOrNull(colIndex) ?: ""
                        val weight = columnWeights.getOrElse(colIndex) { 1.0f }
                        val alignment = alignments.getOrNull(colIndex) ?: MarkdownTag.TableAlignment.Left
                        val textAlign = when (alignment) {
                            MarkdownTag.TableAlignment.Center -> TextAlign.Center
                            MarkdownTag.TableAlignment.Right -> TextAlign.End
                            else -> TextAlign.Start
                        }

                        MarkdownTextView(
                            text = cellText,
                            fontSize = 13.sp,
                            textAlign = textAlign,
                            modifier = Modifier
                                .weight(weight, fill = true)
                                .padding(horizontal = 6.dp)
                        )
                    }
                }

                if (rowIndex < rows.size - 1) {
                    HorizontalDivider(color = theme.colors.border.copy(alpha = 0.5f), thickness = 0.5.dp)
                }
            }
        }
    }
}
