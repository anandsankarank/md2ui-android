package com.amdui.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownAccordion
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownVariable
import com.amdui.style.LocalIsDarkBackground
import com.amdui.style.LocalMarkdownTheme

/**
 * Collapsible disclosure accordion (ADR 014).
 * Supports Chevron and ShowMore styles with full two-zone defaultView and expandedView rendering.
 */
@Composable
fun MarkdownAccordionView(
    accordion: MarkdownAccordion,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val theme = LocalMarkdownTheme.current
    var isExpanded by remember { mutableStateOf(accordion.initiallyOpen) }

    when (accordion.style) {
        MarkdownAccordion.Style.ShowMore -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                // Default View Content (always visible trigger)
                Column(modifier = Modifier.fillMaxWidth()) {
                    for (child in accordion.defaultView) {
                        MarkdownBlockView(child, state = state, onAction = onAction)
                    }
                }

                // Expanded View Content (revealed on tap)
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        for (child in accordion.expandedView) {
                            MarkdownBlockView(child, state = state, onAction = onAction)
                            Spacer(modifier = Modifier.height(theme.dimensions.contentSpacing))
                        }
                    }
                }

                // Show more / Show less toggle button
                TextButton(
                    onClick = { isExpanded = !isExpanded },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        Text(
                            text = if (isExpanded) "Show less" else "Show more",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = theme.colors.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            tint = theme.colors.primary
                        )
                    }
                }
            }
        }

        MarkdownAccordion.Style.Chevron, MarkdownAccordion.Style.Custom -> {
            val arrowRotation by animateFloatAsState(
                targetValue = if (isExpanded) 180f else 0f,
                label = "accordionChevron"
            )
            val isDarkBg = LocalIsDarkBackground.current || theme.colors.onSurface.luminance() > 0.5f
            val shape = RoundedCornerShape(12.dp)

            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .border(
                        width = 1.dp,
                        color = if (isDarkBg) Color.White.copy(alpha = 0.25f) else theme.colors.border,
                        shape = shape
                    )
                    .background(if (isDarkBg) Color.White.copy(alpha = 0.06f) else theme.colors.surface)
            ) {
                // Trigger Row (always visible)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isExpanded = !isExpanded }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (accordion.defaultView.isNotEmpty()) {
                            for (child in accordion.defaultView) {
                                MarkdownBlockView(child, state = state, onAction = onAction)
                            }
                        } else {
                            Text(
                                text = accordion.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDarkBg) Color.White else theme.colors.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary,
                        modifier = Modifier.rotate(arrowRotation)
                    )
                }

                // Expanded View Content (revealed on tap)
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 14.dp)
                    ) {
                        HorizontalDivider(
                            color = if (isDarkBg) Color.White.copy(alpha = 0.15f) else theme.colors.divider.copy(alpha = 0.5f),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        for (child in accordion.expandedView) {
                            MarkdownBlockView(child, state = state, onAction = onAction)
                            Spacer(modifier = Modifier.height(theme.dimensions.contentSpacing))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Legacy overload supporting custom content lambda.
 */
@Composable
fun MarkdownAccordionView(
    accordion: MarkdownAccordion,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    MarkdownAccordionView(
        accordion = accordion,
        modifier = modifier,
        state = null,
        onAction = null
    )
}
