# MarkdownUI Documentation & Reference

MarkdownUI is a lightweight, extensible Markdown renderer for **SwiftUI** designed for interactive applications, documentation readers, and dynamic user interfaces.

---

## 1. Typography & Hierarchy

Six heading levels map automatically to native Apple typography tokens:

# Heading Level 1 (`.largeTitle`)
## Heading Level 2 (`.title`)
### Heading Level 3 (`.title2`)
#### Heading Level 4 (`.title3`)
##### Heading Level 5 (`.headline`)
###### Heading Level 6 (`.subheadline`)

Paragraphs flow naturally with proportional line height and support inline formatting:
- **Bold typography** via `**bold**` or `__bold__`
- *Italic styling* via `*italic*` or `_italic_`
- ***Bold and italic combined***
- Underline: ++emphasized with underline++
- Strikethrough: ~~legacy deprecated text~~
- Inline code spans: `let parser = MarkdownParser()`
- Subscripts & superscripts: H~2~O, CO~2~, and E = mc^2^

---

## 2. Lists & Hierarchies

### Unordered Feature List
- Modern architecture with SAX event streaming
- Reactive two-way state bindings via `@` variables
- Custom container layouts:
  - Horizontal stacks with flexible spacers
  - Flex wrapping chips
  - Multi-column grids
  - Carousel pagers with peeking cards

### Ordered Step List
1. Add `AMarkdownUI` dependency to your `Package.swift`
2. Import the framework in your SwiftUI view: `import AMarkdownUI`
3. Call `MarkdownView(markdown: content)` anywhere in your view hierarchy

---

## 3. Data Tables

| Component | Role | Customization Modifier |
| :--- | :--- | :--- |
| `MarkdownView` | Root document renderer | `.markdownBlockStyle(...)` |
| `MarkdownFlowLayout` | Horizontal wrap layout | `.markdownGroupStyle(...)` |
| `MarkdownCarousel` | Equal-height paging | `.markdownCarouselStyle(...)` |
| `MarkdownActionView` | Button and trigger bridge | `.onMarkdownActionEvent(...)` |

---

## 4. Code Blocks & Quotes

```swift
import SwiftUI
import AMarkdownUI

@main
struct MyApp: App {
    var body: some Scene {
        WindowGroup {
            ScrollView {
                MarkdownView(markdown: loadDocument())
                    .markdownPadding()
            }
        }
    }
}
```

> **Architecture Note**: By decoupling the parser pipeline (using modular line and inline handlers) from the presentation hierarchy, MarkdownUI achieves zero overhead rendering and complete SwiftUI native look-and-feel.

[^reference]: Full specification and extension guide available in SYNTAX.md.
