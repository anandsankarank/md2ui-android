package com.amdui.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.style.LocalMarkdownTheme

/**
 * Animated Shimmer Brush for loading placeholder state.
 */
@Composable
fun rememberShimmerBrush(): Brush {
    val theme = LocalMarkdownTheme.current
    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslation"
    )

    val baseColor = theme.colors.onSurface.copy(alpha = 0.08f)
    val highlightColor = theme.colors.onSurface.copy(alpha = 0.20f)

    return Brush.linearGradient(
        colors = listOf(baseColor, highlightColor, baseColor),
        start = Offset(translateAnim - 300f, translateAnim - 300f),
        end = Offset(translateAnim, translateAnim)
    )
}

/**
 * Renders a shimmering skeleton placeholder container matching Swift and Web.
 */
@Composable
fun MarkdownSkeletonView(
    group: MarkdownBlockType.GroupBlock,
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current
    val shape = RoundedCornerShape(theme.dimensions.cardCornerRadius)
    val shimmerBrush = rememberShimmerBrush()
    val itemCount = if (group.children.isNotEmpty()) group.children.size else 3

    val isCard = group.style is MarkdownGroup.Style.Skeleton ||
            group.style is MarkdownGroup.Style.Card ||
            group.style is MarkdownGroup.Style.PositiveCard ||
            group.style is MarkdownGroup.Style.NegativeCard ||
            group.style is MarkdownGroup.Style.NeutralCard ||
            group.attributes["card"] == "true" ||
            group.attributes["style"]?.contains("card") == true

    val containerModifier = if (isCard) {
        modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, theme.colors.border.copy(alpha = 0.5f), shape)
            .background(theme.colors.surface)
            .padding(horizontal = theme.dimensions.compactCardPaddingHorizontal, vertical = theme.dimensions.compactCardPaddingVertical)
    } else {
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    }

    Column(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Title placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(20.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(shimmerBrush)
        )

        // Subtitle / Body rows
        repeat(itemCount) { idx ->
            val fraction = when (idx % 3) {
                0 -> 1f
                1 -> 0.85f
                else -> 0.65f
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerBrush)
            )
        }

        // Action pill placeholder
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(110.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(shimmerBrush)
        )
    }
}
