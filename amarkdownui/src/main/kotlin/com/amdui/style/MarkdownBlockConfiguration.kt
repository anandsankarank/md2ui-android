package com.amdui.style

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.amdui.entity.MarkdownBlockType

typealias MarkdownBlockContent = @Composable (MarkdownBlockConfiguration) -> Unit

/**
 * Encapsulates the runtime context passed to a custom block decorator lambda on Android Compose.
 */
data class MarkdownBlockConfiguration(
    val block: MarkdownBlockType,
    val defaultContent: @Composable () -> Unit
)

/**
 * CompositionLocal providing consumer-registered custom block decorator overrides.
 */
val LocalMarkdownBlockStyles = compositionLocalOf<Map<String, MarkdownBlockContent>> { emptyMap() }

