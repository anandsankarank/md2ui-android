# AMarkdownUI for Android (Jetpack Compose)

A high-performance Jetpack Compose library and native Android runtime for **A-MDUI** ("Application Markdown UI", powering Server-Driven UI / SDMDUI architectures). Features a streaming SAX-style line parser, reactive two-way state bindings, autonomous responsive layouts (`.amdui` / `.mdui`), and a composable Material 3 design system.

- **Internal Architecture & ADRs**: [ARCHITECTURE.md](ARCHITECTURE.md)
- **iOS Reference Implementation**: [md2ui-swift](https://github.com/anandsankarank/md2ui-swift)
- **Web Reference Runtime**: [md2ui-web](https://github.com/anandsankarank/md2ui-web)
- **Formal Specification & Syntax**: [RFC.md](https://github.com/anandsankarank/MD2UI/blob/main/spec/RFC.md) · [Syntax.md](https://github.com/anandsankarank/MD2UI/blob/main/spec/Syntax.md)

---

## Requirements

- **Android Min SDK**: 24 (Android 7.0+)
- **Compile SDK**: 35+
- **Kotlin**: 2.1+
- **Jetpack Compose**: Compose BOM `2024.12.01`+ (Compose UI 1.7+, Material 3 1.3+)

---

## Installation (Public Beta `0.1.0-beta.1`)

### Option 1: JitPack (Recommended for Beta)

Add JitPack to your root `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Then add the dependency in your app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.anandsankarank:md2ui-android:0.1.0-beta.1")

    // Jetpack Compose & Material 3
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
}
```

### Option 2: Publish Locally via Maven Local

```bash
./gradlew :amarkdownui:publishToMavenLocal
```

Then depend on `implementation("com.amdui:amarkdownui:0.1.0-beta.1")` with `mavenLocal()` enabled.

---

## Basic Usage

Render rich, native-styled markdown in any Compose hierarchy using `MarkdownView`:

```kotlin
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.amdui.MarkdownView

@Composable
fun SimpleArticleScreen() {
    val markdownDoc = """
    # Welcome to AMarkdownUI
    
    This is a **bold** paragraph with inline `code` and an [action link](action:learnMore){primary}.
    
    ::: card
    ### Getting Started
    Autonomous container that neatly wraps reading and form measures.
    :::
    """.trimIndent()

    MarkdownView(
        markdown = markdownDoc,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        onAction = { event ->
            println("Action triggered: ${event.id} with payload: ${event.payload}")
        }
    )
}
```

---

## Two-Way State Binding & Reactive State

`MarkdownView` supports first-class **two-way data binding** using Compose snapshot state, supporting both **Controlled** and **Uncontrolled** component paradigms:

### 1. Controlled Component (Host Manages State)
Pass a `MutableState<Map<String, MarkdownVariable>>` to `MarkdownView`. Host state remains the single source of truth:
* User typing in text inputs updates the host state in real time.
* Action triggers (`set:`, `toggle:`, `clear:`) mutate the host state directly without AST re-parsing.
* Changes made outside `MarkdownView` immediately update rendered interpolations (`{{key}}`), conditional views (`|||`), and form fields.

```kotlin
import androidx.compose.runtime.*
import com.amdui.MarkdownView
import com.amdui.entity.MarkdownVariable

@Composable
fun CheckoutScreen() {
    // Host state single source of truth
    val formState = remember {
        mutableStateOf(
            mapOf(
                "orderId" to MarkdownVariable.StringVal("ORD-9842"),
                "isGift" to MarkdownVariable.BoolVal(false),
                "itemsCount" to MarkdownVariable.NumberVal(3.0)
            )
        )
    }

    MarkdownView(
        markdown = checkoutDoc,
        state = formState,
        onAction = { event ->
            when (event.id) {
                "submitOrder" -> handleOrderSubmission(formState.value)
            }
        }
    )
}
```

> **Safe Default Merging**: When a document contains `@key(val)` defaults or form input defaults, host-supplied values always take precedence. If a key is missing from the host map, document defaults are merged in automatically.

### 2. Uncontrolled Component (Self-Contained)
If state is omitted, `MarkdownView` manages state internally:

```kotlin
MarkdownView(markdown = document)
```

---

## Autonomous Responsive Layouts

Authors write semantic markup without manual pixel widths, column spans, or breakpoint triggers. The Compose engine handles responsiveness automatically:

### 1. Clamped Reading Measure & Form Alignment
* **Paragraphs and Headings**: Clamped to **720dp** (typographic reading measure: 65–75 characters per line).
* **Form Inputs & Selection Lists**: Clamped to **540dp** (standard modal form measure) and left-aligned.
* **Full-Bleed Banners (`::: hero`, `===`)**: Expand edge-to-edge across the screen, ignoring container padding.

### 2. Autonomous Responsive Grid (`::: grid`)
`::: grid` automatically computes responsive column counts and synchronizes equal card heights per row:

```markdown
::: grid
::: card
### Dark Side of the Moon
Classic 1973 progressive rock masterpiece.
:::

::: card
### Abbey Road
Iconic 1969 rock album recorded at EMI studios.
:::

::: card
### Nevermind
Grunge defining record of the 90s.
:::
:::
```

#### Mobile & Dynamic Type Parity
* **Wide Displays ($\ge 720\text{dp}$)**: Auto-fills columns using a $140\text{dp}$ minimum cell footprint.
* **Mobile Phones ($< 600\text{dp}$)**:
  - **Standard Font Scale ($\le 1.0$)**: Guarantees **2 columns** with compact gap ($12\text{dp}$) and card padding ($12\text{dp} \times 14\text{dp}$).
  - **Enlarged Accessibility Font Scale ($> 1.25$, Android Font/Display Scaling)**: Automatically collapses to **1 column (full-width list style)**, preventing text clipping, word wrapping breaks, and button truncation.

### 3. Auto-Flex Container (`::: auto`)
Dynamically partitions elements using the **70% threshold rule**:

```markdown
::: auto
::: card
### Main Overview
Extensive details occupying greater than 70% width claim their own row.
:::

::: card
### Quick Metric A
Shares row 50/50.
:::

::: card
### Quick Metric B
Shares row 50/50.
:::
:::
```

### 4. Horizontal Rows (`::: row`) & Flow Ribbons (`::: flow`)
* `::: row`: Horizontal flex row where items share row space evenly.
* `::: flow`: Horizontal wrapping chip ribbon with consistent spacing.

---

## Metric KPI Cards with Trend Indicators (`### $128k {+14.2%}`)

Compose production-grade dashboard metrics in 3 lines of Markdown:

```markdown
::: grid
::: card
### $128,450 {+14.2%}
**Monthly Recurring Revenue**
period="vs last month"
[View Details](action:revenueDetails){primary}
:::

::: card
### 1.18% {-0.4% good}
**Customer Churn**
Lowest churn rate in 12 months.
:::

::: card
### 99.98% {neutral}
**SLA Uptime**
Global edge performance.
:::
:::
```

* **Positive Growth**: `{+14.2%}` renders a green `↑ +14.2%` capsule.
* **Negative Decline**: `{-1.4%}` renders a red `↓ -1.4%` capsule.
* **Inverted Metrics**: Appending `good` (e.g. `### 1.18% {-0.4% good}`) marks a decrease as positive green. Appending `bad` marks an increase as destructive red.
* **Accessibility**: Emits full TalkBack content descriptions (*"Increased by 14.2%, versus last month"*).

---

## Single-Line Action Rows & The 3 Golden Rules

Create action button bars without boilerplate container fences using **The 3 Golden Rules**:

```markdown
<!-- Split Cancel / Confirm -->
[Cancel](action:dismiss){ghost} ... [Confirm](action:confirm){primary}

<!-- Centered Actions -->
... [Decline](action:no) [Accept](action:yes){primary} ...

<!-- Trailing Submit Button -->
... [Submit Order](action:submit){primary}

<!-- 50/50 Equal Split Width -->
[Decline](action:no) = [Accept](action:yes){primary}
```

* **`...` (Three dots / ellipsis)**: Flexible spacer (`Spacer(Modifier.weight(1f))`).
* **`=` (Equal operator)**: Equal flex-grow distribution across container width.
* **Style Shorthands**: `{primary}`, `{secondary}`, `{ghost}`, `{destructive}`, `{plain}`.

---

## Interactive Forms & Real-Time Validation

```markdown
::: card
### User Registration

??? fullName "Full Name" placeholder="Jane Doe" required
??? workEmail: email "Work Email" placeholder="jane@company.com" required

??? password
typeOf: password
label: Password
placeholder: At least 8 characters
secure: true
required: Password is required.
rule: length >= 8 -> "Password must be at least 8 characters."
???

??? role "Engineering Role" options=["Frontend", "Backend", "Mobile", "DevOps"] singleSelection
??? newsletter "Subscribe to developer updates" toggle default=true

---

[Create Account](submit: registerForm(fullName, workEmail, password)){primary}
:::
```

---

## Theming & Material 3 Integration

`MarkdownView` natively integrates with Material 3 and can be styled via `MarkdownTheme`:

```kotlin
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.amdui.MarkdownView
import com.amdui.style.MarkdownTheme
import com.amdui.style.LocalMarkdownTheme

@Composable
fun ThemedMarkdownContent() {
    val customTheme = MarkdownTheme.current().copy(
        primaryColor = MaterialTheme.colorScheme.primary,
        cardCornerRadius = 16.dp,
        containerPadding = 20.dp
    )

    CompositionLocalProvider(LocalMarkdownTheme provides customTheme) {
        MarkdownView(markdown = document)
    }
}
```

---

## Custom Namespaced Styles (`MarkdownCustomBody`)

Register custom domain components (such as charts, biometric inputs, or bespoke cards) using namespaced identifiers (`app:statCard`):

```markdown
::: app:chartCard
title: Revenue Analytics
type: area
---
Jan, 12000
Feb, 14500
Mar, 19200
:::
```

In your Kotlin Compose code:

```kotlin
val registry = MarkdownCustomStyleRegistry()
registry.registerGroup("app:chartCard") { config ->
    val title = config.attributes["title"] ?: "Chart"
    val csvData = config.body.table(delimiter = ",")
    
    Card {
        Text(title, style = MaterialTheme.typography.titleMedium)
        MyCustomChartView(data = csvData)
    }
}
```

---

## Architecture & Design Decisions

For full technical details on parser tokenization, Compose layout traits, state architecture, and the complete list of Architecture Decision Records (ADRs 001–018), read [ARCHITECTURE.md](ARCHITECTURE.md).