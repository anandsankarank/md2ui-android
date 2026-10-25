package com.amdui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownMetricDelta
import com.amdui.style.LocalMarkdownTheme

/**
 * Metric badge rendering KPI deltas next to headers (ADR 013).
 */
@Composable
fun MarkdownMetricView(
    delta: MarkdownMetricDelta,
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current

    val (bgColor, borderColor, textColor) = when (delta.polarity) {
        MarkdownMetricDelta.Polarity.Positive -> Triple(
            theme.colors.positiveBackground,
            theme.colors.positiveBorder,
            theme.colors.positiveText
        )
        MarkdownMetricDelta.Polarity.Negative -> Triple(
            theme.colors.negativeBackground,
            theme.colors.negativeBorder,
            theme.colors.negativeText
        )
        MarkdownMetricDelta.Polarity.Neutral -> Triple(
            theme.colors.neutralBackground,
            theme.colors.neutralBorder,
            theme.colors.neutralText
        )
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(bgColor)
                .border(1.dp, borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = "${delta.arrow} ${delta.deltaText}",
                color = textColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (delta.period != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = delta.period,
                color = theme.colors.onSurfaceSecondary,
                fontSize = 12.sp
            )
        }
    }
}

