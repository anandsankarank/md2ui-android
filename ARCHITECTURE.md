# MarkdownUI Android Architecture & Design Decisions

This document provides a comprehensive overview of the internal architecture, design principles, subsystem pipelines, and Architecture Decision Records (ADRs) for engineers maintaining and extending **MarkdownUI for Android (Jetpack Compose)**.

For public API integration, installation, and usage examples, refer to [README.md](file:///Users/anand/Documents/GitHub/MD2UI/packages/android/README.md).  
For the markdown syntax specification, refer to the [A-MDUI RFC & Syntax Specification](file:///Users/anand/Documents/GitHub/MD2UI/packages/swift/SYNTAX.md).

---

## 1. Architectural Principles & Goals

1. **High-Performance Streaming Pipeline**: Markdown is processed via a streaming SAX-style line parser rather than building heavy in-memory AST hierarchies. This guarantees minimal garbage collection (GC) pressure on Android, low frame latency, and direct event emission into Jetpack Compose UI accumulators.
2. **Autonomous Ergonomics (Zero Layout Parameters in Markdown)**: Content authors compose pure semantic markdown without hardcoding pixel widths, column counts, or breakpoint parameters. The Android Compose layout engine autonomously measures container width and enforces ergonomic reading and form standards (720dp reading measure, 540dp form measure).
3. **Strict Cross-Platform Parity with iOS & Web**: Structural groupings (`:::`) use the exact 10 canonical semantic names (`row`, `column`, `grid`, `flow`, `carousel`, `auto`, `card`, `hero`, `plain`, `spacer`). Zero shorthand aliases (`col`, `vertical`, `horizontal` are strictly rejected) to ensure 100% identical rendering across Android, iOS, and Web.
4. **Compose-Idiomatic Theming & Environment**: Visual attributes (typography, Material 3 palettes, card elevations, shapes, form inputs, accordions) are completely decoupled from document parsing and resolved via Compose `CompositionLocal` providers (`LocalMarkdownTheme`, `LocalMarkdownPalette`, `LocalMarkdownValues`).
5. **Strict Thread Safety & State Isolation**: All parser handlers, expression evaluators, and registries are designed with thread safety (immutable data classes, atomic references, and stateless parsers) to ensure 100% stability across concurrent background coroutines and unit test runners.

---

## 2. High-Level Architecture Overview

```mermaid
graph TD
    A["Raw A-MDUI (.amdui / .mdui) String"] --> B["MarkdownSAXParser"]
    B --> C["MarkdownHandlerRegistry (Priority-Ordered Handlers)"]
    C --> D["Streaming SAX Events (MarkdownTag)"]
    D --> E["MarkdownUIAccumulator"]
    E --> F["List&lt;ParsedBlockType&gt; Intermediate Representation"]
    F --> G["MarkdownBlockView (Composable Dispatcher)"]
    G --> H["AdaptiveColumnLayout (Autonomous Container Measure)"]
    H --> I["Jetpack Compose Modifiers & Material 3 Components"]
```

The rendering lifecycle is divided into five distinct phases:
1. **Lexing & Line Handling**: `MarkdownSAXParser` steps through document lines and routes each line to the first registered `MarkdownLineHandler` that claims the syntax.
2. **Inline Processing**: Inline tokenizer scans for character-level tokens (bold, italic, code, action links, variables/interpolation `{{key}}`, metric delta tags, and custom style spans).
3. **SAX Event Emission**: The parser notifies `MarkdownSAXParserListener` of opening/closing tags and text chunks (`startElement`, `endElement`, `characters`).
4. **Block Accumulation**: `MarkdownUIAccumulator` consumes streaming events and builds an immutable list of structured blocks (`List<ParsedBlockType>`).
5. **Adaptive Layout & Rendering**: `MarkdownView` presents blocks inside `AdaptiveColumnLayout`, where Compose custom layout policies enforce content clamping, auto-flex distribution, responsive grids, and full-bleed hero breakouts.

---

## 3. Parser & Handler Subsystem (`com.amdui.parser`)

### 3.1 Streaming SAX Parser (`MarkdownSAXParser`)
Unlike monolithic tree-based Markdown parsers that recursively allocate nodes for the entire document, `MarkdownSAXParser` performs a single forward pass:
* **Context Protocol (`MarkdownParserContext`)**: Exposes document state, dynamic rule registries, variable stores, and tag emission methods to handlers.
* **Stateless Delegation**: Emits `startElement(MarkdownTag)`, `endElement(MarkdownTag)`, and `characters(String)` to `MarkdownSAXParserListener`.
* **Zero-Allocation Line Iteration**: Operates over CharSequences and string slices to minimize Android memory allocations during list scrolling.

### 3.2 Handler Registry (`MarkdownHandlerRegistry`)
The parser delegates line matching to a chain of responsibility governed by `MarkdownHandlerRegistry`. Handlers are evaluated in a strict, deterministic priority order identical to the iOS reference implementation:

| Order | Handler Name | Trigger / Syntax | Responsibility |
| :---: | :--- | :--- | :--- |
| **1** | `MarkdownPanelHandler` | `>>> sheet`, `>>> page` | Intercepts modal and full-screen panel definitions before inner lines execute. |
| **2** | `LoopHandler` | `~~~ items as item` | Consumes template loops and records iterations. |
| **3** | `DataVariableHandler` | `@dataset([ ... ])` | Pre-parses JSON arrays/objects into structured data variables. |
| **4** | `RuleDefinitionHandler` | `/// field: rule` | Compiles declarative validation rules into the validation engine. |
| **5** | `MarkdownInputHandler` | `??? id: text` | Interactive form inputs (multi-line blocks and single-line shorthands). |
| **6** | `AccordionHandler` | `^^^ id: title` | Collapsible disclosure sections. |
| **7** | `ConditionalHandler` | `\|\|\| condition` | State-driven conditional view blocks. |
| **8** | `ActionHandler` | `!!! button` | Multi-line action buttons and event triggers. |
| **9** | `CodeBlockHandler` | ```` ```code ```` | Fenced code blocks with optional syntax highlighting identifier. |
| **10** | `EmptyLineHandler` | Empty / whitespace | Closes pending soft-breaks and unconstrained blocks. |
| **11** | `BlockquoteHandler` | `> quote` | Quotation blocks. |
| **12** | `GroupHandler` | `::: style` | Semantic container layout blocks (direct archetypes and anonymous containers). |
| **13** | `ListHandler` | `- `, `* `, `1. ` | Unordered and ordered lists with nested depth tracking. |
| **14** | `TableRowHandler` | `\| A \| B \|` | Pipe table rows with column alignment. |
| **15** | `FootnoteDefinitionHandler` | `[^id]: note` | Footnote definitions collected for document footer. |
| **16** | `HeaderHandler` | `# H1` .. `###### H6` | Headings and KPI metric cards (`### $128k {+14.2%}`). |
| **17** | `ImageHandler` | `![alt](url)` | Standalone block images. |
| **18** | `ActionLinkHandler` | `[Label](action:...){...}`, `... [Action]` | Standalone action links, flexible spacers (`...`), and equal split (`=`). |
| **19** | `DividerHandler` | `---`, `===` | Standard (720dp clamped) and full-bleed (edge-to-edge) dividers. |
| **20** | `ParagraphHandler` | Any prose line | Fallback handler for all standard text lines. |

### 3.3 Implicit Close Handshake
Blocks like pipe tables and nested lists have no explicit closing delimiter; they close implicitly upon encountering a blank line or a mutually exclusive block:
* Handlers implement `MarkdownImplicitCloseHandler.close()`.
* When a conflicting block begins, the parser calls `parser.closeImplicitBlocks(excluding = this)`.
* This cleanly terminates open blocks without lookahead buffers or AST backtracking.

### 3.4 Shorthand Desugaring
* **`ActionLinkHandler` (The 3 Golden Rules)**: Standalone lines containing only action buttons (`[Label](action:...)`), spacers (`...`), and equal split operators (`=`) desugar into row groups without requiring multi-line `::: row` blocks.
* **`HeaderHandler` (KPI Metric Cards — ADR 016)**: Headings with trailing delta attributes (`### $128,450 {+14.2%}`) tokenize into `MarkdownTag.Metric` containing value, trend arrow, sentiment polarity, and period subtitle.
* **Direct Archetypes & Anonymous Containers**: `:::` alone maps to `.plain` (transparent column stack); `::: card`, `::: grid`, `::: auto` parse directly without requiring dummy IDs or `style: ...` headers.
* **Single-Line Form Inputs**: Immediate tokenization and emission of `.startElement(Input)` and `.endElement(Input)` for 1-line declarations (`??? email "Work Email"`).

---

## 4. Adaptive Layout Engine (`com.amdui.adaptive`)

A core innovation of MarkdownUI is its **container-aware layout engine**, implemented in Jetpack Compose via custom `Layout` composables.

```
Available Container Width (e.g. 1080dp Android Tablet Landscape)
│
├─ Full-Bleed Banner (::: hero / ===) ──────────────────────────────────> Spans 100% (1080dp)
│
├─ Content Reading Measure (Paragraphs / Headings) ────> Clamped to 720dp
│
├─ Form Controls (::: auto or vertical ???) ───────────> Clamped to 540dp (Modal Form Sheet)
│
└─ Container-Following (Tables / Dividers / Buttons) ──> Matches 540dp / 720dp (No dead space)
```

### 4.1 Inner Width Resolution Algorithm (`AdaptiveColumnLayout`)
Standard Compose `Column` either forces children to wrap their intrinsic content or stretch to `.fillMaxWidth()`. `AdaptiveColumnLayout` dynamically measures available container constraints and computes an ergonomic content column:

1. **Measurement Filter Traits**:
   * Elements with `Modifier.markdownBleedLayout()` (`::: hero`, `===`) bypass container margins and span 100% of available width.
   * Elements with `Modifier.markdownIgnoreInContainerSizing()` (`---`, tables, carousels) do not dictate the container width, preventing artificial blowouts on tablets.
2. **Sample Content Sizing**:
   * Content-driving elements (paragraphs, headings, form inputs) are measured under unconstrained (`Constraints(maxWidth = Infinity)`) and constrained width proposals.
3. **Resolve Clamping**:
   * $\text{targetWidth} = \min(\text{availableWidth}, \text{maxContentWidth})$.
   * If no explicit content width is detected, it defaults to modal form measure: $\min(\text{availableWidth}, 540\text{dp})$.
   * If a maximum container override is set in `LocalMarkdownTheme`, $\text{targetWidth} = \min(\text{targetWidth}, \text{maxCap})$.

### 4.2 Auto-Flex Algorithm (`AdaptiveFlexLayout`, `::: auto`)
1. **70% Threshold Rule**: If a child's intrinsic width exceeds 70% of available width, it claims its own dedicated full-width row.
2. **Option B (Flex-Grow)**: Items requiring $\le 70\%$ share rows side-by-side. Unused horizontal space is distributed evenly among items on the row, ensuring cards fill the row cleanly on tablet while stacking seamlessly on phones.

### 4.3 Autonomous Responsive Grid Algorithm (`MarkdownGridLayout`, `::: grid`)
Following the cross-platform specification and Solution 2:
1. **Auto-Fill Dynamic Columns**: On wide displays ($\ge 720\text{dp}$), column count derives from:
   $$\text{columns} = \max\left(1, \left\lfloor \frac{\text{availableWidth} + \text{spacing}}{\text{minCellWidth} + \text{spacing}} \right\rfloor\right)$$
   where default $\text{minCellWidth} = 140\text{dp}$ and $\text{spacing} = 16\text{dp}$.
2. **Compact Screen Rule (Phone Form Factors $< 600\text{dp}$)**:
   - **Standard Font Scale ($\le 1.0$)**: Guarantees **2 columns** with compact gap ($12\text{dp}$) and compact card padding ($12\text{dp} \times 14\text{dp}$).
   - **Enlarged Accessibility Font Scale ($> 1.25$, Android Font Size / Display Size)**: Automatically collapses to **1 column (full-width list style)**, preventing text clipping and awkward word hyphenation.
3. **Per-Row Equal Heights**: Measures all cells in a row and forces them to match the tallest sibling, ensuring perfectly aligned card footers and action buttons.

### 4.4 Flow Layout (`MarkdownFlowLayout`, `::: flow`)
Wraps child elements horizontally with a uniform gap ($8\text{dp} - 12\text{dp}$). Ideal for tag ribbons, selection chips, and badge groups. Implemented using Compose's native `FlowRow` with equal spacing and alignment.

---

## 5. Reactive State, Data Binding & Evaluation (`com.amdui.entity`)

### 5.1 Recursive `MarkdownVariable` Tree
`MarkdownVariable` is a sealed class hierarchy representing primitive values, JSON objects, and arrays:

```kotlin
sealed class MarkdownVariable {
    data class StringVal(val value: String) : MarkdownVariable()
    data class NumberVal(val value: Double) : MarkdownVariable()
    data class BoolVal(val value: Boolean) : MarkdownVariable()
    data class DateVal(val value: Long) : MarkdownVariable()
    data class ObjectVal(val value: Map<String, MarkdownVariable>) : MarkdownVariable()
    data class ArrayVal(val value: List<MarkdownVariable>) : MarkdownVariable()
}
```

* **Automatic Object Flattening**: Deeply nested `.ObjectVal` maps are flattened into dot-notation keys (e.g., `receipt.id`, `user.profile.name`) for direct interpolation `{{key}}` and rule evaluation.
* **Multi-Format ISO 8601 Date Parsing**: Handles standard ISO 8601 timestamps, UTC offsets, fractional seconds, and date-only (`YYYY-MM-DD`) strings.

### 5.2 Controlled & Uncontrolled State Modes
`MarkdownView` supports first-class two-way data binding through Compose `MutableState<Map<String, MarkdownVariable>>`:
* **Controlled Mode**: Passing an external `state: MutableState<Map<String, MarkdownVariable>>` establishes the host as the single source of truth. User keystrokes, checkbox selections, and action triggers (`set:`, `toggle:`, `clear:`) mutate host state in real time without AST re-parsing.
* **Uncontrolled Mode**: If omitted, `MarkdownView` internally allocates `remember { mutableStateOf(emptyMap()) }` and merges in-document defaults (`@key(...)`).
* **Document Default Merging**: Document-level `@key(...)` declarations populate missing keys without overwriting host-supplied state.

### 5.3 Unified Rule AST Evaluator (`MarkdownRuleExpr`)
Validation rules (`/// field: rule`) and conditional blocks (`||| condition`) share a unified expression AST compiled by `MarkdownRuleExprParser`:
* **Logical**: `And`, `Or`, `Not`, `Truthy(field)`
* **Equality & Inequality**: `Equals(field, value)`, `NotEquals(field, value)`
* **Cross-Field Equality**: `EqualsField(lhs, rhs)` (e.g. `confirmPassword == password`)
* **Set Membership**: `InSet(field, values)`, `NotInSet(field, values)` (e.g. `role in ['admin', 'manager']`)
* **Regex Matching**: `RegexMatch(field, pattern)`
* **Numeric Comparison**: `NumericLT`, `NumericGT`, `NumericLTE`, `NumericGTE`
* **Array Selection Count**: `CountEQ`, `CountNEQ`, `CountLT`, `CountGT` (e.g. `interests# >= 2`)
* **Type-Coercive Evaluation**: Evaluates live against `Map<String, MarkdownVariable>`, safely coercing numbers, booleans, and string representations.

### 5.4 Scoped Template Loops (`LoopHandler`)
Template loops (`~~~ items as item`) expand child blocks for each record:
* Injects iteration aliases: `{{item.name}}`, `{{item.price}}`.
* Automatically exposes metadata tokens: `$loop.index` (0-based), `$loop.index1` (1-based), `$loop.count`, `$loop.first`, `$loop.last`, `$loop.even`, `$loop.odd`.
* Live state changes in array collections automatically re-render loop items without losing focus on active inputs.

---

## 6. View & Theme Architecture (`com.amdui.style`, `com.amdui.ui`)

### 6.1 CompositionLocal Hierarchy
Styling cascades through Compose `CompositionLocal` providers:
```
Default Material 3 Tokens (tokens.kt)
  └─ LocalMarkdownTheme (Global theme overrides)
      └─ LocalMarkdownPalette (Color, typography, shape overrides)
          └─ Document Inline Attributes (::: card bg: brand)
```

### 6.2 Whole-Row Hit-Testing & Accessibility
* Interactive rows (accordion chevrons, selection cards, toggle switches, action buttons) apply `Modifier.fillMaxWidth().clickable { ... }`.
* Eliminates dead click areas between labels and trailing controls.
* Emits semantics tags (`Role.Button`, `Role.Checkbox`, `contentDescription`) for Android TalkBack accessibility.

### 6.3 Namespaced Custom Styles (`MarkdownStyleIdentifier`)
Consuming apps can register custom components (biometric prompts, chart cards, custom pickers) using namespaced identifiers (`app:statCard`, `custom:pinPad`):
* Parse-time separation ensures zero collision with core built-in archetypes.
* Custom body payloads are accessed through `MarkdownCustomBody` (`.raw`, `.lines`, `.keyValues`, `.decodeJson<T>()`).

### 6.4 Named Panel Delegation (`>>>panelId`)
* Fenced definitions (`>>> sheetId`) register with `MarkdownPanelRegistry`.
* Action buttons (`content: >>>sheetId`) and input helper notes (`notes: >>>sheetId`) embed named panels in modal bottom sheets (`ModalBottomSheet`) or pushed full-screen dialogs.

---

## 7. Architecture Decision Records (ADRs)

### ADR 001: Streaming SAX-Style Line Parser in Kotlin
* **Status**: Accepted
* **Context**: Parsing complete Markdown ASTs into deeply nested node objects produces heavy GC churn and frame drops on Android during fast scrolling.
* **Decision**: Implement a streaming SAX-style line-by-line parser emitting `MarkdownTag` events directly into Compose accumulator structures.
* **Consequences**: Fast single-pass execution, predictable memory footprint, zero recursive stack overflows on large documents.

### ADR 002: Elimination of Ambiguous Layout Shorthands (`col`, `horizontal`)
* **Status**: Accepted
* **Context**: Sibling platforms previously suffered confusion from redundant aliases (`::: col` vs `::: column`).
* **Decision**: Restrict container layout archetypes strictly to 10 canonical names: `row`, `column`, `grid`, `flow`, `carousel`, `auto`, `card`, `hero`, `plain`, `spacer`.
* **Consequences**: Complete 1:1 cross-platform parity with iOS and Web.

### ADR 003: Container-Following Layout Traits via Compose `ParentDataModifier`
* **Status**: Accepted
* **Context**: Full-width elements (dividers `---`, tables, carousels) naturally want to expand to maximum available constraints, which artificially forces vertical containers to blow out to screen edges on tablets.
* **Decision**: Implement `Modifier.markdownIgnoreInContainerSizing()` using Compose `ParentDataModifier`. The custom layout engine ignores these elements during container width resolution.
* **Consequences**: Text and form cards tightly wrap content; dividers and tables stretch to the resolved container width without dead margins.

### ADR 004: Auto-Flex 70% Threshold + Option B Flex-Grow
* **Status**: Accepted
* **Context**: Responsive multi-card layouts need to sit side-by-side on wide screens but stack cleanly on phones without media queries.
* **Decision**: Elements $> 70\%$ width claim full rows; elements $\le 70\%$ share rows with even flex-grow space distribution.
* **Consequences**: Flawless responsive behavior across phones, foldables, and tablets.

### ADR 005: Clamped Typographic (720dp) & Form (540dp) Measures
* **Status**: Accepted
* **Context**: Paragraphs spanning full width on 10-inch tablets cause severe reading fatigue.
* **Decision**: Clamp prose paragraphs to 720dp (65–75 CPL) and form containers to 540dp.
* **Consequences**: Out-of-the-box ergonomic layouts matching Material 3 large-screen guidelines.

### ADR 006: Thread-Safe Atomic Handler Registry
* **Status**: Accepted
* **Context**: Concurrent unit tests and background parsing jobs could mutate shared parser registries.
* **Decision**: Use `AtomicReference` and immutable handler lists in `MarkdownHandlerRegistry`.
* **Consequences**: 100% thread safety across multi-threaded coroutine dispatchers and parallel test suites.

### ADR 007: Whole-Row Hit-Testing in Compose
* **Status**: Accepted
* **Context**: Tapping transparent gaps between labels and trailing switches resulted in missed clicks.
* **Decision**: Enforce `Modifier.fillMaxWidth().clickable(indication = ripple())` across all interactive rows.
* **Consequences**: Native, tactile Android touch feedback across entire row bounds.

### ADR 008: Parse-Time Custom Style Holding (`Custom(name, attributes)`)
* **Status**: Accepted
* **Context**: Runtime dictionary lookups for standard styles (`card`, `primary`) degrade Compose rendering performance.
* **Decision**: Parse-time categorization: built-in styles map to sealed class instances; custom styles map to `Custom(name, attrs)`.
* **Consequences**: Zero dictionary lookups for standard styles; O(1) sealed class pattern matching in Compose.

### ADR 009: Unified `MarkdownCustomBody` Container
* **Status**: Accepted
* **Context**: Consuming apps writing custom components repeatedly reinvented CSV, key-value, and JSON parsing boilerplate.
* **Decision**: Provide `MarkdownCustomBody` with `.raw`, `.lines`, `.keyValues`, and `.decodeJson<T>()`.
* **Consequences**: Consistent, safe data extraction for custom widgets with zero boilerplate.

### ADR 010: Standalone Action Links as Native Action Blocks (`ActionLinkHandler`)
* **Status**: Accepted
* **Context**: Multi-line `!!!` buttons added excessive ceremony for simple single-line buttons.
* **Decision**: Intercept standalone lines matching `[Label](action:...){...}` and emit `MarkdownTag.Action` events with identical styling to `!!!` blocks.
* **Consequences**: Concise 1-line button authoring with full theme and container width adaptation.

### ADR 011: Named Panel Delegation (`>>>panelId`)
* **Status**: Accepted
* **Context**: Embedding complex markdown inside button labels or input helper notes caused syntax corruption.
* **Decision**: Allow actions and inputs to reference named panels (`content: >>>panelId`, `notes: >>>panelId`) rendered via Compose `ModalBottomSheet` or dialogs.
* **Consequences**: Reusable rich view components without AST nesting issues.

### ADR 012: Anonymous Groups (`:::`) & Direct Archetypes
* **Status**: Accepted
* **Context**: Early syntax required dummy IDs and `style: card \n ---` headers.
* **Decision**: Support `:::` alone (plain column) and `::: card`, `::: grid` directly on the fence line.
* **Consequences**: Intuitive, minimal authoring ergonomics.

### ADR 013: Exclusion of Manual Spacing and Column Attributes
* **Status**: Accepted
* **Context**: Manual parameters (`columns: 3`, `spacing: 16`) break responsiveness across phones and tablets.
* **Decision**: Strictly disallow manual columns and spacing in document syntax; layout engine derives geometry dynamically.
* **Consequences**: 100% fluid responsiveness across all Android device form factors.

### ADR 014: Elimination of Manual `full` Width Attribute
* **Status**: Accepted
* **Context**: Authors struggled deciding when buttons should stretch or hug.
* **Decision**: The layout engine autonomously determines button width: expanding in grids, cards, and mobile screens; hugging in horizontal rows.
* **Consequences**: Clean button markup with zero layout distortion.

### ADR 015: Single-Line Multi-Action Rows (`...` and `=`)
* **Status**: Accepted
* **Context**: Laying out split or centered buttons previously required 6 lines of container ceremony.
* **Decision**: Support standalone action lines with `...` (flexible spacer) and `=` (equal flex-grow).
* **Consequences**: Elegant, concise button rows governed by The 3 Golden Rules.

### ADR 016: Metric KPI Cards with Delta Indicators (`### $128k {+14.2%}`)
* **Status**: Accepted
* **Context**: Composing KPI cards required complex tables or custom view injections.
* **Decision**: Extend ATX headings with `{+14.2%}` trend capsules, sentiment polarity, and period subtitles.
* **Consequences**: Beautiful, accessible metric tiles authored in 3 lines.

### ADR 017: Two-Way Data Binding with Compose Snapshot State
* **Status**: Accepted
* **Context**: One-way state injection causes state drift and synchronization lag in forms.
* **Decision**: Provide first-class two-way binding via Compose `MutableState<Map<String, MarkdownVariable>>`.
* **Consequences**: Idiomatic Compose state hoisting, immediate reactivity, and zero AST re-parsing on keystrokes.

### ADR 018: A-MDUI Normative Standard & Downstream `md2ui` CLI Separation
* **Status**: Accepted
* **Context**: Need to avoid conflating the formal language specification with downstream developer CLI tools.
* **Decision**: Standardize on **A-MDUI** as the formal specification and runtime standard; reserve **`md2ui`** as the downstream CLI tool.
* **Consequences**: Crystal-clear architectural separation across all platform SDKs.

---

## 8. Directory & Source Code Layout

```
packages/android/amarkdownui/src/main/kotlin/com/amdui/
├── MarkdownView.kt                 # Primary Compose entry point (`MarkdownView`)
├── MarkdownTheme.kt                # CompositionLocals & theme configurations
├── adaptive/                       # Autonomous container layout engines
│   ├── AdaptiveColumnLayout.kt     # Adaptive vertical stack with 700dp/540dp clamping
│   ├── AdaptiveFlexLayout.kt       # 70% threshold + Option B flex-grow (`::: auto`)
│   ├── MarkdownGridLayout.kt       # Responsive auto-fill grid with mobile 2-col adaptation
│   ├── MarkdownFlowLayout.kt       # Horizontal wrapping flow layout (`::: flow`)
│   └── MarkdownLayoutModifiers.kt  # ParentDataModifiers (IgnoreInContainer, Bleed)
├── entity/                         # Core models, AST types & state structures
│   ├── MarkdownVariable.kt         # Recursive sealed class state tree & JSON parsing
│   ├── MarkdownBlockType.kt        # Parsed block intermediate representation
│   ├── MarkdownGroup.kt            # Group archetypes and container styles
│   ├── MarkdownAction.kt           # Action buttons, triggers and referenced panels
│   ├── MarkdownInput.kt            # Form inputs, single/multi-selection models
│   ├── MarkdownAccordion.kt        # Accordion model
│   ├── MarkdownMetricDelta.kt      # KPI trend & delta capsule badge model
│   ├── MarkdownRule.kt             # Validation rule model
│   └── MarkdownRuleExpr.kt         # Rule & conditional expression AST evaluator
├── parser/                         # SAX streaming parser & line/inline handlers
│   ├── MarkdownSAXParser.kt        # Streaming line parser
│   ├── MarkdownHandlerRegistry.kt  # Priority-ordered handler registry
│   ├── MarkdownLineHandler.kt      # Handler interface
│   ├── MarkdownInlineTokenizer.kt  # Inline character tokenizer
│   ├── MarkdownRuleExprParser.kt   # Compiles condition strings into MarkdownRuleExpr
│   ├── ActionLinkHandler.kt        # Single-line action row tokenizer
│   └── handlers/                   # 20 standard line handlers (Header, List, Table, etc.)
├── style/                          # Component styling & custom style registries
│   ├── MarkdownColorPalette.kt     # Material 3 color mapping
│   ├── MarkdownCustomBody.kt       # Unified domain payload container
│   ├── MarkdownGroupStyle.kt       # Card, hero, neutral card styling
│   └── MarkdownButtonStyle.kt      # Primary, secondary, ghost, destructive buttons
└── ui/                             # Composable UI renderers
    ├── MarkdownBlockView.kt        # Block renderer dispatcher
    ├── MarkdownMetricView.kt       # KPI card header & delta badge renderer
    ├── MarkdownActionView.kt       # Action button renderer
    ├── MarkdownInputView.kt        # Form input renderer
    ├── MarkdownAccordionView.kt    # Accordion disclosure renderer
    ├── MarkdownConditionalView.kt  # Conditional block renderer
    ├── MarkdownTableView.kt        # Pipe table renderer
    └── MarkdownTextView.kt         # Inline rich text renderer (AnnotatedString)
```
