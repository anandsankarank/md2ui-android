package com.amdui.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.amdui.MarkdownView
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownVariable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF1E5BB8),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFD8E2FF),
                    onPrimaryContainer = Color(0xFF001A41),
                    secondary = Color(0xFF565E71),
                    onSecondary = Color.White,
                    secondaryContainer = Color(0xFFDBE2F9),
                    onSecondaryContainer = Color(0xFF131C2B),
                    tertiary = Color(0xFF715573),
                    onTertiary = Color.White,
                    tertiaryContainer = Color(0xFFFBD7FC),
                    onTertiaryContainer = Color(0xFF29132D),
                    error = Color(0xFFBA1A1A),
                    onError = Color.White,
                    errorContainer = Color(0xFFFFDAD6),
                    onErrorContainer = Color(0xFF410002),
                    background = Color(0xFFF8F9FA),
                    onBackground = Color(0xFF1A1C1E),
                    surface = Color.White,
                    onSurface = Color(0xFF1A1C1E),
                    surfaceVariant = Color(0xFFEFF1F5),
                    onSurfaceVariant = Color(0xFF44474F),
                    outline = Color(0xFF74777F),
                    outlineVariant = Color(0xFFD8DCE2)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFFF9FAFB)
                ) {
                    DemoApp()
                }
            }
        }
    }
}

/**
 * Available Demo Documents directly matching the iOS implementation.
 */
enum class DemoDocument(
    val title: String,
    val subtitle: String,
    val filename: String,
    val ext: String,
    val isPrimaryTab: Boolean = false
) {
    // Primary Tabs (matching iOS TabView)
    Guide("Syntax Guide", "Reference Documentation", "Guide", "md", true),
    Showcase("Showcase", "Full Feature Tour", "Showcase", "mdui", true),
    Examples("Examples Index", "Case Studies & Workflows", "Examples", "mdui", true),
    AIChat("AI Chat", "Live LLM Agent Studio", "Showcase", "mdui", true),

    // Specific Case Studies
    Store("Store Demo", "Global Broadband Flow", "Sample", "mdui"),
    Albums("Albums & Loops", "Dynamic Looped Records", "AlbumSample", "mdui"),
    Dashboard("Executive Dashboard", "KPIs & Short Forms", "Dashboard", "mdui"),
    Checkout("Cart & Checkout", "Retail Bag & Multi-Step Payment", "Checkout", "mdui"),
    Todo("Todo Task List", "Dynamic Tasks, Toggles & Live Summary", "Todo", "mdui"),
    Survey("Appointment Survey", "Paginated Question Wizard & Scoped Validation", "AppointmentSurvey", "mdui"),
    Charts("Charts Demo", "Visual Data Analytics", "Charts", "mdui");

    companion object {
        val primaryTabs = listOf(Guide, Showcase, Examples, AIChat)
        val exampleDemos = listOf(Albums, Store, Dashboard, Checkout, Todo, Survey, Charts)
    }
}

enum class ViewMode(val label: String) {
    Preview("Preview"),
    Editor("Live Edit"),
    Split("Split")
}

@Composable
fun LiveMduiEditor(
    content: String,
    onContentChange: (String) -> Unit,
    filename: String,
    modifier: Modifier = Modifier,
    onReset: (() -> Unit)? = null
) {
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    var isCopied by remember { mutableStateOf(false) }
    val lineCount = remember(content) { content.lines().size }
    val byteCount = remember(content) { content.toByteArray(Charsets.UTF_8).size }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0F172A))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF1E293B))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "✎ $filename",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF38BDF8)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$lineCount lines · $byteCount B",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF94A3B8)
            )
            Spacer(modifier = Modifier.weight(1f))

            if (onReset != null) {
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("Reset", fontSize = 11.sp, color = Color(0xFFCBD5E1))
                }
            }

            TextButton(
                onClick = {
                    clipboardManager.setText(AnnotatedString(content))
                    isCopied = true
                    coroutineScope.launch {
                        delay(2000)
                        isCopied = false
                    }
                },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (isCopied) "✓ Copied" else "📋 Copy",
                    fontSize = 11.sp,
                    color = if (isCopied) Color(0xFF34D399) else Color(0xFFCBD5E1)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            BasicTextField(
                value = content,
                onValueChange = onContentChange,
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = Color(0xFFE2E8F0),
                    lineHeight = 18.sp
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoApp() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    var selectedPrimaryTab by remember { mutableStateOf(DemoDocument.Showcase) }
    var selectedExampleDemo by remember { mutableStateOf<DemoDocument?>(null) }
    var viewMode by remember { mutableStateOf(ViewMode.Preview) }
    var fontScaleMultiplier by remember { mutableFloatStateOf(1.0f) }

    // Active document is either the selected example or the active primary tab
    val activeDocument = selectedExampleDemo ?: selectedPrimaryTab

    // Document markdown content
    var markdownContent by remember(activeDocument) {
        mutableStateOf(MarkdownDocumentLoader.load(context, activeDocument.filename, activeDocument.ext))
    }

    // Reactive State dictionary bridged into MarkdownView
    val state = remember(activeDocument) {
        mutableStateOf<Map<String, MarkdownVariable>>(emptyMap())
    }

    // Toast HUD notification state
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var isCopied by remember { mutableStateOf(false) }

    fun showToast(message: String) {
        toastMessage = message
        coroutineScope.launch {
            delay(3500)
            if (toastMessage == message) {
                toastMessage = null
            }
        }
    }

    // Action event handler with simulated backend logic matching iOS
    val handleAction: (MarkdownAction) -> Unit = { action ->
        val trigger = action.trigger
        val label = action.label.trim().removeSurrounding("**").trim()

        when (trigger) {
            is MarkdownAction.Trigger.Action -> {
                val payload = trigger.payload.lowercase()
                showToast("Action event: [${trigger.payload}]")

                // Handle navigation events
                when {
                    payload.contains("store") -> selectedExampleDemo = DemoDocument.Store
                    payload.contains("album") -> selectedExampleDemo = DemoDocument.Albums
                    payload.contains("dashboard") -> selectedExampleDemo = DemoDocument.Dashboard
                    payload.contains("checkout") || payload.contains("cart") -> selectedExampleDemo = DemoDocument.Checkout
                    payload.contains("todo") || payload.contains("task") -> selectedExampleDemo = DemoDocument.Todo
                    payload.contains("survey") || payload.contains("appointment") -> selectedExampleDemo = DemoDocument.Survey
                    payload.contains("chart") -> selectedExampleDemo = DemoDocument.Charts
                }

                // Simulated backend quick order flow
                if (trigger.payload == "placeQuickOrder") {
                    coroutineScope.launch {
                        val current = state.value.toMutableMap()
                        current["orderState"] = MarkdownVariable.StringVal("processing")
                        state.value = current
                        showToast("Logistics gateway: Authorizing dispatch…")

                        delay(2500)

                        val updated = state.value.toMutableMap()
                        val receiptMap = mapOf(
                            "id" to MarkdownVariable.StringVal("MDUI-8942-X"),
                            "total" to MarkdownVariable.StringVal("$49.00"),
                            "eta" to MarkdownVariable.StringVal("Tomorrow by 10:00 AM (Express Fleet)"),
                            "billingLast4" to MarkdownVariable.StringVal("Visa •••• 4242")
                        )
                        updated["receipt"] = MarkdownVariable.ObjectVal(receiptMap)
                        receiptMap.forEach { (k, v) -> updated["receipt.$k"] = v }
                        updated["orderState"] = MarkdownVariable.StringVal("completed")
                        state.value = updated
                        showToast("Order #MDUI-8942-X confirmed by backend! Receipt rendered.")
                    }
                }
            }
            is MarkdownAction.Trigger.Submit -> {
                val formId = trigger.formId
                showToast("Form [$formId] submitted")

                if (formId == "checkoutForm") {
                    coroutineScope.launch {
                        val current = state.value.toMutableMap()
                        current["checkoutStep"] = MarkdownVariable.StringVal("processing")
                        state.value = current
                        showToast("Authorizing retail payment…")

                        delay(1800)

                        val updated = state.value.toMutableMap()
                        val orderId = "RET-${Random.nextInt(10000, 99999)}"
                        updated["orderId"] = MarkdownVariable.StringVal(orderId)
                        updated["checkoutStep"] = MarkdownVariable.StringVal("receipt")
                        state.value = updated
                        showToast("Payment approved! Order $orderId confirmed.")
                    }
                }
            }
            is MarkdownAction.Trigger.OpenPanel,
            is MarkdownAction.Trigger.Composite,
            is MarkdownAction.Trigger.Set,
            is MarkdownAction.Trigger.Toggle,
            is MarkdownAction.Trigger.Clear,
            is MarkdownAction.Trigger.InsertItem,
            is MarkdownAction.Trigger.RemoveItem,
            is MarkdownAction.Trigger.Dismiss -> {
                // Handled natively by MarkdownView (panels/sheets and state updates)
            }
            else -> {
                if (label.isNotEmpty()) {
                    showToast("Action triggered: $label")
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = activeDocument.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color(0xFF111827)
                        )
                        Text(
                            text = activeDocument.subtitle,
                            fontSize = 11.sp,
                            color = Color(0xFF6B7280)
                        )
                    }
                },
                actions = {
                    // Custom segmented Preview / Markdown Switch (avoids SubcomposeLayout in TopAppBar)
                    Row(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFF3F4F6))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ViewMode.values().forEach { mode ->
                            val isSelected = viewMode == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) Color.White else Color.Transparent)
                                    .clickable { viewMode = mode }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color(0xFF1D4ED8) else Color(0xFF4B5563)
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {

                // Top Primary Navigation Tabs (matching iOS TabView: Guide, Showcase, Examples)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    DemoDocument.primaryTabs.forEach { tabDoc ->
                        val isSelected = selectedPrimaryTab == tabDoc && selectedExampleDemo == null
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedPrimaryTab = tabDoc
                                selectedExampleDemo = null
                            },
                            label = {
                                Text(
                                    text = tabDoc.title,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF2563EB),
                                selectedLabelColor = Color.White,
                                containerColor = Color(0xFFF3F4F6),
                                labelColor = Color(0xFF374151)
                            )
                        )
                    }
                }

                // Secondary Carousel for Specific Examples (when Examples or an example is selected)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Case Studies:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF4B5563),
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            DemoDocument.exampleDemos.forEach { demo ->
                                FilterChip(
                                    selected = selectedExampleDemo == demo,
                                    onClick = {
                                        if (selectedExampleDemo == demo) {
                                            selectedExampleDemo = null
                                        } else {
                                            selectedExampleDemo = demo
                                            selectedPrimaryTab = DemoDocument.Examples
                                        }
                                    },
                                    label = { Text(demo.title, fontSize = 11.sp) },
                                    modifier = Modifier.padding(end = 4.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFDBEAFE),
                                        selectedLabelColor = Color(0xFF1D4ED8)
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Dynamic Type / Font Scale Simulation Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Type Scale: ${String.format("%.1f", fontScaleMultiplier)}x",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF6B7280)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Slider(
                                value = fontScaleMultiplier,
                                onValueChange = { fontScaleMultiplier = it },
                                valueRange = 0.85f..2.0f,
                                steps = 4,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Main Content Display: Rendered Preview or Raw Markdown
                val currentDensity = LocalDensity.current
                val adjustedDensity = Density(
                    density = currentDensity.density,
                    fontScale = currentDensity.fontScale * fontScaleMultiplier
                )

                CompositionLocalProvider(LocalDensity provides adjustedDensity) {
                    if (activeDocument == DemoDocument.AIChat) {
                        AIChatScreen(onToast = ::showToast)
                    } else {
                        when (viewMode) {
                            ViewMode.Preview -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    MarkdownView(
                                        markdown = markdownContent,
                                        state = state,
                                        onAction = handleAction
                                    )
                                }
                            }
                            ViewMode.Editor -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    LiveMduiEditor(
                                        content = markdownContent,
                                        onContentChange = { markdownContent = it },
                                        filename = "${activeDocument.filename}.${activeDocument.ext}",
                                        onReset = {
                                            markdownContent = MarkdownDocumentLoader.load(
                                                context,
                                                activeDocument.filename,
                                                activeDocument.ext
                                            )
                                        }
                                    )
                                }
                            }
                            ViewMode.Split -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    LiveMduiEditor(
                                        content = markdownContent,
                                        onContentChange = { markdownContent = it },
                                        filename = "${activeDocument.filename}.${activeDocument.ext}",
                                        modifier = Modifier.weight(1f),
                                        onReset = {
                                            markdownContent = MarkdownDocumentLoader.load(
                                                context,
                                                activeDocument.filename,
                                                activeDocument.ext
                                            )
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    HorizontalDivider(color = Color(0xFFE5E7EB), thickness = 1.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "✨ Live Rendered UI (Auto-Recomputing)",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF6B7280)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1.2f)
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                            .padding(vertical = 4.dp)
                                    ) {
                                        MarkdownView(
                                            markdown = markdownContent,
                                            state = state,
                                            onAction = handleAction
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating Action Toast HUD (matching iOS ActionToastHUD)
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(99f)
                    .padding(top = 10.dp, start = 16.dp, end = 16.dp)
            ) {
                toastMessage?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1F2937),
                        shadowElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = msg,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { toastMessage = null },
                                modifier = Modifier.clip(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = Color(0xFF9CA3AF)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
