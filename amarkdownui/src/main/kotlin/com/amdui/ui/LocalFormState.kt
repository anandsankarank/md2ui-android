package com.amdui.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import com.amdui.entity.MarkdownInput

/**
 * CompositionLocal holding live validation error messages keyed by inputId / group.
 */
val LocalInputErrors = compositionLocalOf<MutableState<Map<String, String>>> {
    mutableStateOf(emptyMap())
}

/**
 * CompositionLocal holding all parsed inputs in the active document for form scoping.
 */
val LocalDocumentInputs = compositionLocalOf<List<MarkdownInput>> {
    emptyList()
}

/**
 * CompositionLocal holding all parsed document validation rules (///).
 */
val LocalDocumentRules = compositionLocalOf<List<com.amdui.entity.MarkdownRule>> {
    emptyList()
}

/**
 * CompositionLocal holding parsed footnote definitions keyed by footnote ID.
 */
val LocalMarkdownFootnotes = compositionLocalOf<Map<String, String>> {
    emptyMap()
}

/**
 * CompositionLocal callback dispatched when an inline footnote reference [^id] is clicked.
 */
val LocalOnFootnoteClick = compositionLocalOf<((String) -> Unit)?> {
    null
}

/**
 * CompositionLocal callback dispatched when an inline action link [label](action:trigger) is clicked.
 */
val LocalOnAction = compositionLocalOf<((com.amdui.entity.MarkdownAction) -> Unit)?> {
    null
}

/**
 * CompositionLocal indicating whether the parent [com.amdui.MarkdownView] executes action state mutations
 * inside its `onAction` handler so child [MarkdownActionView] buttons do not double-apply mutations.
 */
val LocalActionExecutorProvided = compositionLocalOf {
    false
}
