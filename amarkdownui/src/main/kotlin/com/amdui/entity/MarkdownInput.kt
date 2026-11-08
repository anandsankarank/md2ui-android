package com.amdui.entity

/**
 * Interactive form input validation rule.
 */
data class MarkdownInputValidationRule(
    val failsIf: MarkdownRuleExpr,
    val errorMessage: String
)

/**
 * Interactive form input model.
 */
data class MarkdownInput(
    val id: String,
    val type: InputType = InputType.Text,
    val label: String? = null,
    val placeholder: String? = null,
    val defaultValue: MarkdownVariable? = null,
    val isSecure: Boolean = false,
    val isRequired: Boolean = false,
    val requiredMessage: String? = null,
    val ruleExpression: String? = null,
    val validationRules: List<MarkdownInputValidationRule> = emptyList(),
    val options: List<Option> = emptyList(),
    val min: Double? = null,
    val max: Double? = null,
    val step: Double? = null,
    val helperNotes: String? = null,
    val notesPanelId: String? = null,
    val style: String? = null,
    val attributes: Map<String, String> = emptyMap()
) {
    val inputId: String get() = attributes["group"] ?: id
    val isDisabled: Boolean
        get() = attributes["disabled"]?.equals("true", ignoreCase = true) == true ||
            attributes["enabled"]?.equals("false", ignoreCase = true) == true

    data class Option(
        val id: String,
        val label: String,
        val subtitle: String? = null,
        val icon: String? = null
    )

    enum class InputType {
        Text,
        Email,
        Phone,
        Password,
        Number,
        Toggle,
        Slider,
        DatePicker,
        SingleSelection,
        Selections,
        TextArea,
        Segmented,
        Progress,
        SearchablePicker;

        companion object {
            fun fromString(str: String): InputType = when (str.trim().lowercase()) {
                "email" -> Email
                "phone", "tel", "telephone" -> Phone
                "password" -> Password
                "number", "decimal" -> Number
                "toggle", "switch" -> Toggle
                "slider" -> Slider
                "date", "datepicker" -> DatePicker
                "singleselection", "radio" -> SingleSelection
                "selections", "checkbox", "multi" -> Selections
                "textarea", "multiline" -> TextArea
                "segmented" -> Segmented
                "progress" -> Progress
                "searchablepicker", "searchable", "picker", "select" -> SearchablePicker
                else -> Text
            }
        }
    }
}
