package com.amdui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownTag
import com.amdui.style.LocalMarkdownTheme
import com.amdui.style.MarkdownTheme

/**
 * Modifier that decorates an adaptive card container for compact mobile viewports.
 * Can be used or overridden to customize card surface, borders, corners, and padding.
 */
fun Modifier.markdownAdaptiveTableCard(
    theme: MarkdownTheme,
    shape: Shape = RoundedCornerShape(theme.dimensions.cardCornerRadius)
): Modifier = this
    .fillMaxWidth()
    .clip(shape)
    .background(theme.colors.surfaceVariant.copy(alpha = 0.35f))
    .border(1.dp, theme.colors.border.copy(alpha = 0.5f), shape)
    .padding(14.dp)

/**
 * Modifier that decorates the adaptive category column badge.
 */
fun Modifier.markdownAdaptiveTableBadge(
    theme: MarkdownTheme,
    shape: Shape = RoundedCornerShape(4.dp)
): Modifier = this
    .clip(shape)
    .background(theme.colors.primary.copy(alpha = 0.12f))
    .padding(horizontal = 6.dp, vertical = 2.dp)

/**
 * Native Adaptive Table Composable (ADR 015):
 * Automatically switches between a multi-column TableView on wide viewports
 * and a vertical Card stack on compact mobile screens.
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

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 560.dp && numCols > 2

        if (isCompact) {
            // Adaptive Compact Card Stack for Mobile
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rows.forEach { row ->
                    Box(
                        modifier = Modifier.markdownAdaptiveTableCard(theme)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Primary Identifier Header
                            if (row.isNotEmpty() && headers.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.markdownAdaptiveTableBadge(theme)
                                    ) {
                                        MarkdownTextView(
                                            text = headers.first().uppercase(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = theme.colors.primary
                                        )
                                    }
                                    MarkdownTextView(
                                        text = row.first(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = theme.colors.onSurface
                                    )
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = theme.colors.border.copy(alpha = 0.5f)
                                )
                            }

                            // Key-Value data fields
                            for (col in 1 until numCols) {
                                val header = headers.getOrNull(col) ?: ""
                                val cellText = row.getOrNull(col) ?: "—"
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    MarkdownTextView(
                                        text = header.uppercase(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.colors.onSurfaceSecondary
                                    )
                                    MarkdownTextView(
                                        text = cellText,
                                        fontSize = 13.sp,
                                        color = theme.colors.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Traditional Multi-Column Table View
            val columnWeights = remember(headers, rows, numCols) {
                (0 until numCols).map { col ->
                    val hLen = headers.getOrNull(col)?.length ?: 0
                    val maxRowLen = rows.maxOfOrNull { it.getOrNull(col)?.length ?: 0 } ?: 0
                    val charLen = maxOf(hLen, maxRowLen)
                    1.0f + (charLen.coerceIn(0, 40) / 20.0f)
                }
            }

            Box(
                modifier = Modifier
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
                            .padding(vertical = 10.dp, horizontal = 12.dp),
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
                                    .padding(horizontal = 4.dp)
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
                                .padding(vertical = 9.dp, horizontal = 12.dp),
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
                                        .padding(horizontal = 4.dp)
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
    }
}
