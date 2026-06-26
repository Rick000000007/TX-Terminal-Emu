package com.example.terminal

import android.content.Context
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class TerminalInputView(
    context: Context, 
    private val onKey: (String) -> Unit,
    private val debugLog: (String) -> Unit
) : View(context) {
    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    private var lastActionTime = 0L
    private var lastActionChar = ""

    private fun dispatchKey(char: String) {
        if (char == "\r" || char == "\n" || char == "\u007F") {
            val now = System.currentTimeMillis()
            if (char == lastActionChar && (now - lastActionTime) < 100) {
                // Ignore duplicate action character within 100ms
                return
            }
            lastActionTime = now
            lastActionChar = char
        }
        onKey(char)
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_NULL
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, true) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                debugLog("INPUT_VIEW_RECEIVED commitText('$text')")
                if (text != null) {
                    dispatchKey(text.toString())
                }
                return true
            }
            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                debugLog("INPUT_VIEW_RECEIVED setComposingText('$text')")
                if (text != null) {
                    dispatchKey(text.toString())
                }
                return true
            }
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                android.util.Log.d("TX_INPUT_TRACE", "deleteSurroundingText(before=$beforeLength)")
                for (i in 0 until beforeLength) {
                    dispatchKey("\u007F")
                }
                return true
            }
        }
    }
    
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        debugLog("INPUT_VIEW_RECEIVED onKeyDown keyCode=$keyCode")
        val char = event.unicodeChar
        if (char > 0) {
            dispatchKey(char.toChar().toString())
            return true
        } else if (keyCode == KeyEvent.KEYCODE_DEL) {
            dispatchKey("\u007F")
            return true
        } else if (keyCode == KeyEvent.KEYCODE_ENTER) {
            dispatchKey("\r")
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

val TerminalBackground = Color(0xFF121212) // Pure professional slate black
val TerminalGreen = Color(0xFF00FF80) // Beautiful high-contrast futuristic neon green/teal
val TerminalText = Color(0xFFECEFF1) // Balanced Material 3 slate white
val KeyBackground = Color(0xFF212121) // Premium dark keypad keys
val KeyActiveBackground = Color(0xFF00FF80) // Neon highlight when control is active

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(viewModel: TerminalViewModel) {
    val sessions by viewModel.sessions.collectAsState()
    val activeIndex by viewModel.activeSessionIndex.collectAsState()
    val startupStatus by viewModel.startupStatus.collectAsState()
    
    val activeSession = sessions.getOrNull(activeIndex)
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    
    // Dropdown state for session selector
    var showSessionMenu by remember { mutableStateOf(false) }
    var settingsVersion by remember { mutableStateOf(0) }

    val sharedPrefs = context.getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE)
    var scrollbackLimit by remember { mutableStateOf(sharedPrefs.getInt("scrollback_limit", 10000)) }

    LaunchedEffect(activeSession, scrollbackLimit) {
        activeSession?.setMaxScrollback(scrollbackLimit)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (TerminalFocusManager.wasFocused) {
                    TerminalFocusManager.requestFocus(showIme = TerminalFocusManager.wasImeVisible)
                }
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.saveSessionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    
    val isImeVisible = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    LaunchedEffect(isImeVisible) {
        TerminalFocusManager.wasImeVisible = isImeVisible
        if (isImeVisible) {
            activeSession?.autoFollowBottom = true
        }
    }
    
    fun sendInput(input: String) {
        activeSession?.autoFollowBottom = true
        if (ctrlActive && input.length == 1) {
            val char = input[0]
            if (char in 'a'..'z') {
                activeSession?.sendInput((char - 'a' + 1).toChar().toString())
            } else if (char in 'A'..'Z') {
                activeSession?.sendInput((char - 'A' + 1).toChar().toString())
            } else {
                activeSession?.sendInput(input)
            }
            ctrlActive = false
        } else if (altActive && input.length == 1) {
            activeSession?.sendInput("\u001b$input")
            altActive = false
        } else {
            activeSession?.sendInput(input)
        }
    }

    Scaffold(
        containerColor = TerminalBackground
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().imePadding()) {
            if (startupStatus != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TerminalBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        // Futuristic premium logo
                        Text(
                            text = """
                                ┌──────────────────────────────────────┐
                                │  ████████╗██╗  ██╗    ████████╗███╗  │
                                │  ╚══██╔══╝╚██╗██╔╝    ╚══██╔══╝╚██║  │
                                │     ██║    ╚███╔╝   █████╗██║   ╚██║ │
                                │     ██║    ██╔██╗   ╚════╝██║   ██║  │
                                │     ██║   ██╔╝ ██╗        ██║   ██║  │
                                │     ╚═╝   ╚═╝  ╚═╝        ╚═╝   ╚═╝  │
                                └──────────────────────────────────────┘
                            """.trimIndent(),
                            color = TerminalGreen,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 24.dp)
                        )
                        
                        Text(
                            text = "TX TERMINAL",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 4.sp
                        )
                        
                        Text(
                            text = "PREMIUM COMMAND STATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 2.sp,
                            modifier = Modifier.padding(top = 4.dp, bottom = 32.dp)
                        )
                        
                        // Clean status card
                        androidx.compose.material3.Card(
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF1E1E1E)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .padding(bottom = 32.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF333333))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                                ) {
                                    Text(text = "CPU Architecture", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                    Text(text = "AArch64 [ARM64]", color = TerminalGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                                ) {
                                    Text(text = "Runtime Environment", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                    Text(text = "POSIX PTY", color = TerminalGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
                                ) {
                                    Text(text = "Status", color = Color.LightGray, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                    Text(text = startupStatus ?: "INITIALIZING", color = Color(0xFF00E5FF), fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        
                        // Beautiful linear progress
                        androidx.compose.material3.LinearProgressIndicator(
                            color = TerminalGreen,
                            trackColor = Color(0xFF2B2B2B),
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
            } else if (activeSession != null) {
                // Production-quality rounded top toolbar (Fixed Height 48dp)
                Surface(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // TX branding Logo
                        Text(
                            text = "TX",
                            color = TerminalGreen,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(end = 24.dp)
                        )
                        
                        // Active Session Selector Dropdown Button
                        Box {
                            Row(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp))
                                    .clickable { showSessionMenu = true }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = activeSession.name,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Select Session",
                                    tint = TerminalGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            
                            DropdownMenu(
                                expanded = showSessionMenu,
                                onDismissRequest = { showSessionMenu = false }
                            ) {
                                sessions.forEachIndexed { idx, s ->
                                    DropdownMenuItem(
                                        text = { 
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (idx == activeIndex) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .background(TerminalGreen, androidx.compose.foundation.shape.CircleShape)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                }
                                                Text(
                                                    text = s.name, 
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = if (idx == activeIndex) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (idx == activeIndex) TerminalGreen else Color.Unspecified
                                                )
                                            }
                                        },
                                        onClick = {
                                            viewModel.switchSession(idx)
                                            showSessionMenu = false
                                        },
                                        trailingIcon = {
                                            if (sessions.size > 1) {
                                                IconButton(
                                                    onClick = {
                                                        viewModel.closeSession(idx)
                                                        showSessionMenu = false
                                                    },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Close Session",
                                                        tint = Color.Red,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Close All Sessions", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showSessionMenu = false
                                        SessionManager.closeAllSessions(context)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Exit TX Terminal", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        showSessionMenu = false
                                        SessionManager.exitTerminal(context)
                                    }
                                )
                            }
                        }
                        
                        Spacer(modifier = Modifier.weight(1f))
                        
                        // New Session Button (+)
                        IconButton(
                            onClick = { viewModel.createNewSession(isFirstLaunch = false) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add Session",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Close Current Session Button (Trash / Delete)
                        IconButton(
                            onClick = { viewModel.closeSession(activeIndex) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Close Current Session",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Developer Settings Button (Settings)
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Terminal Output Area
                val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                val terminalFocused by TerminalFocusManager.terminalFocused.collectAsState()
                val renderState by activeSession.renderState.collectAsState()
                
                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp)) {
                    TerminalView(
                        sessionId = activeSession.id,
                        renderState = renderState,
                        selectionController = activeSession.selectionController,
                        isFocused = terminalFocused,
                        initialScrollYValue = activeSession.scrollYValue,
                        initialAutoFollowBottom = activeSession.autoFollowBottom,
                        onScrollChanged = { scroll, autoFollow ->
                            activeSession.scrollYValue = scroll
                            activeSession.autoFollowBottom = autoFollow
                        },
                        onSelectionChanged = { activeSession.setSelection(it) },
                        onCopy = { 
                            val text = activeSession.getSelectionText(it)
                            clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(text))
                            activeSession.selectionController.clearSelection()
                            activeSession.setSelection(null)
                        },
                        onShare = {
                            val text = activeSession.getSelectionText(it)
                            val sendIntent = android.content.Intent().apply {
                                action = android.content.Intent.ACTION_SEND
                                putExtra(android.content.Intent.EXTRA_TEXT, text)
                                type = "text/plain"
                            }
                            val shareIntent = android.content.Intent.createChooser(sendIntent, null)
                            context.startActivity(shareIntent)
                            activeSession.selectionController.clearSelection()
                            activeSession.setSelection(null)
                        },
                        onCommandSubmit = { sendInput(it) },
                        onFocusChange = { activeSession.setFocused(it) },
                        onDebugInfo = { android.util.Log.d("TerminalInput", it) },
                        onResize = { rows, cols -> activeSession.resize(rows, cols) },
                        settingsVersion = settingsVersion,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Extra Keys Panel repositioned beautifully at the bottom, just above soft keyboard
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(KeyBackground)
                        .padding(vertical = 2.dp)
                ) {
                    ExtraKey(modifier = Modifier.weight(1f), label = "ESC", onClick = { sendInput("\u001B") })
                    ExtraKey(modifier = Modifier.weight(1f), label = "CTRL", active = ctrlActive, onClick = { ctrlActive = !ctrlActive })
                    ExtraKey(modifier = Modifier.weight(1f), label = "ALT", active = altActive, onClick = { altActive = !altActive })
                    ExtraKey(modifier = Modifier.weight(1f), label = "TAB", onClick = { sendInput("\t") })
                    ExtraKey(modifier = Modifier.weight(1f), label = "↑", onClick = { sendInput("\u001B[A") })
                    ExtraKey(modifier = Modifier.weight(1f), label = "↓", onClick = { sendInput("\u001B[B") })
                    ExtraKey(modifier = Modifier.weight(1f), label = "←", onClick = { sendInput("\u001B[D") })
                    ExtraKey(modifier = Modifier.weight(1f), label = "→", onClick = { sendInput("\u001B[C") })
                }
            }
            if (showSettings) {
                SettingsDialog(onDismiss = { 
                    showSettings = false 
                    scrollbackLimit = sharedPrefs.getInt("scrollback_limit", 10000)
                    settingsVersion++
                })
            }
        }
    }
}

@Composable
fun ExtraKey(modifier: Modifier = Modifier, label: String, active: Boolean = false, onClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    Box(
        modifier = modifier
            .padding(1.dp)
            .background(if (active) KeyActiveBackground else KeyBackground, RoundedCornerShape(4.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = if (active) Color.Black else Color.White),
                onClick = {
                    triggerHapticFeedback(context)
                    onClick()
                }
            )
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label, 
            color = if (active) Color.Black else Color.White, 
            fontFamily = FontFamily.Monospace, 
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}

@Composable
fun TerminalView(
    sessionId: Int,
    renderState: TerminalRenderState,
    selectionController: SelectionController,
    isFocused: Boolean,
    initialScrollYValue: Float,
    initialAutoFollowBottom: Boolean,
    onScrollChanged: (Float, Boolean) -> Unit,
    onSelectionChanged: (SelectionRange?) -> Unit,
    onCopy: (SelectionRange) -> Unit,
    onShare: (SelectionRange) -> Unit,
    onCommandSubmit: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onDebugInfo: (String) -> Unit,
    onResize: (Int, Int) -> Unit,
    settingsVersion: Int = 0,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    
    val fontSizes = listOf(9.sp, 11.sp, 13.sp, 15.sp, 17.sp, 19.sp, 21.sp)
    val sharedPrefs = context.getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE)
    var fontSizeIndex by remember { mutableStateOf(sharedPrefs.getInt("font_size_idx", 2)) }
    var cursorStyle by remember { mutableStateOf(sharedPrefs.getString("cursor_style", "BAR") ?: "BAR") }
    var accumulatedZoom by remember { mutableStateOf(1f) }
    
    LaunchedEffect(settingsVersion) {
        cursorStyle = sharedPrefs.getString("cursor_style", "BAR") ?: "BAR"
    }
    
    var lastInputTime by remember { mutableStateOf(0L) }
    
    val currentFontSize = fontSizes[fontSizeIndex]
    
    // Setup cell paint and measurements
    val textPaint = remember {
        android.graphics.Paint().apply {
            typeface = android.graphics.Typeface.create("sans-serif-monospace", android.graphics.Typeface.NORMAL)
            isAntiAlias = true
        }
    }
    
    val terminalPaddingPx = with(density) { 8.dp.toPx() }
    
    val fontSizePx = with(density) { currentFontSize.toPx() }
    textPaint.textSize = fontSizePx
    val fontMetrics = textPaint.fontMetrics
    val charWidth = textPaint.measureText("W")
    val charHeight = fontMetrics.bottom - fontMetrics.top
    
    var lastMeasuredWidth by remember { mutableStateOf(0) }
    var lastMeasuredHeight by remember { mutableStateOf(0) }
    
    val snapshot = renderState.snapshot
    val scrollback = snapshot?.scrollback ?: emptyList()
    val activeBuffer = snapshot?.activeBuffer ?: emptyList()
    val totalRows = scrollback.size + activeBuffer.size
    val viewportRows = snapshot?.rows ?: 24
    
    val maxScrollY = maxOf(0f, (totalRows - viewportRows) * charHeight)
    var scrollY by remember(sessionId) { mutableStateOf(initialScrollYValue) }
    
    // Automatically follow output when at bottom
    var autoFollowBottom by remember(sessionId) { mutableStateOf(initialAutoFollowBottom) }
    
    LaunchedEffect(scrollY, autoFollowBottom) {
        onScrollChanged(scrollY, autoFollowBottom)
    }
    
    LaunchedEffect(totalRows, maxScrollY, autoFollowBottom) {
        if (autoFollowBottom && !selectionController.isActive) {
            scrollY = maxScrollY
        } else {
            scrollY = scrollY.coerceIn(0f, maxScrollY)
        }
    }
    
    // Handle cursor blinking animation loop
    var cursorBlinkState by remember { mutableStateOf(true) }
    LaunchedEffect(renderState.cursorAbsRow, renderState.cursorCol, lastInputTime) {
        cursorBlinkState = true
        while (isActive) {
            delay(500)
            if (System.currentTimeMillis() - lastInputTime > 500) {
                cursorBlinkState = !cursorBlinkState
            } else {
                cursorBlinkState = true
            }
        }
    }
    
    val scrollableState = rememberScrollableState { delta ->
        val newScrollY = (scrollY - delta).coerceIn(0f, maxScrollY)
        val consumed = scrollY - newScrollY
        scrollY = newScrollY
        
        // Detect if user scrolled up
        if (newScrollY < maxScrollY - 20f) {
            autoFollowBottom = false
        } else {
            autoFollowBottom = true
        }
        consumed
    }

    var inputViewRef: TerminalInputView? by remember { mutableStateOf(null) }
    
    val scrollbarAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (scrollableState.isScrollInProgress) 0.65f else 0f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 300),
        label = "scrollbarAlpha"
    )

    Box(
        modifier = modifier
            .onSizeChanged { size ->
                lastMeasuredWidth = size.width
                lastMeasuredHeight = size.height
            }
            .background(TerminalBackground)
            .scrollable(
                state = scrollableState,
                orientation = Orientation.Vertical
            )
            .pointerInput(maxScrollY) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1) {
                            val zoom = event.calculateZoom()
                            if (zoom != 1f) {
                                accumulatedZoom *= zoom
                                if (accumulatedZoom > 1.25f) {
                                    fontSizeIndex = minOf(fontSizes.size - 1, fontSizeIndex + 1)
                                    sharedPrefs.edit().putInt("font_size_idx", fontSizeIndex).apply()
                                    accumulatedZoom = 1f
                                } else if (accumulatedZoom < 0.75f) {
                                    fontSizeIndex = maxOf(0, fontSizeIndex - 1)
                                    sharedPrefs.edit().putInt("font_size_idx", fontSizeIndex).apply()
                                    accumulatedZoom = 1f
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(charWidth, charHeight, totalRows, maxScrollY, snapshot) {
                detectTapGestures(
                    onTap = { offset ->
                        if (selectionController.isActive) {
                            selectionController.clearSelection()
                            onSelectionChanged(null)
                        } else {
                            // Link tapping on welcome screen
                            if (charHeight > 0 && charWidth > 0 && snapshot != null) {
                                val targetRowY = (scrollY + offset.y - terminalPaddingPx).coerceAtLeast(0f)
                                val row = (targetRowY / charHeight).toInt().coerceIn(0, totalRows - 1)
                                val col = ((offset.x - terminalPaddingPx) / charWidth).toInt().coerceAtLeast(0)
                                
                                val screenRow = if (row < scrollback.size) {
                                    scrollback.getOrNull(row)
                                } else {
                                    val activeIdx = row - scrollback.size
                                    activeBuffer.getOrNull(activeIdx)
                                }
                                if (screenRow != null) {
                                    val sb = java.lang.StringBuilder()
                                    screenRow.cells.forEach { sb.append(it.text) }
                                    val rowText = sb.toString().trim()
                                    
                                    when (rowText) {
                                        "About" -> {
                                            if (col in 0..4) onCommandSubmit("about\n")
                                        }
                                        "Help" -> {
                                            if (col in 0..3) onCommandSubmit("help\n")
                                        }
                                        "Repo" -> {
                                            if (col in 0..3) onCommandSubmit("repo\n")
                                        }
                                        "Setup Storage" -> {
                                            if (col in 0..12) onCommandSubmit("storage\n")
                                        }
                                    }
                                }
                            }
                        }
                        TerminalFocusManager.requestFocus()
                    },
                    onLongPress = { offset ->
                        if (charHeight > 0 && charWidth > 0) {
                            triggerHapticFeedback(context)
                            val targetRowY = (scrollY + offset.y - terminalPaddingPx).coerceAtLeast(0f)
                            val row = (targetRowY / charHeight).toInt().coerceIn(0, totalRows - 1)
                            val col = ((offset.x - terminalPaddingPx) / charWidth).toInt().coerceAtLeast(0)
                            
                            val bounds = findWordBoundsAt(row, col, snapshot)
                            if (bounds != null) {
                                selectionController.isActive = true
                                selectionController.startPos = SelectionPosition(row, bounds.first)
                                selectionController.endPos = SelectionPosition(row, bounds.second)
                            } else {
                                selectionController.startSelection(row, col)
                            }
                            onSelectionChanged(selectionController.getRange())
                        }
                    }
                )
            }
    ) {
        // High-performance direct custom GPU Canvas drawing loop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            
            if (charHeight <= 0f || charWidth <= 0f || snapshot == null) return@Canvas
            
            val visibleHeight = canvasHeight - terminalPaddingPx * 2
            val startRowIndex = (scrollY / charHeight).toInt().coerceIn(0, totalRows)
            val endRowIndex = minOf(totalRows, startRowIndex + (visibleHeight / charHeight).toInt() + 2)
            
            val rectPaint = android.graphics.Paint().apply {
                style = android.graphics.Paint.Style.FILL
            }
            
            val defaultFg = TerminalText
            val defaultBg = TerminalBackground
            val selectionRange = selectionController.getRange()
            
            // Loop and draw visible terminal rows
            for (absRowIdx in startRowIndex until endRowIndex) {
                val screenRow = if (absRowIdx < scrollback.size) {
                    scrollback.getOrNull(absRowIdx)
                } else {
                    val activeIdx = absRowIdx - scrollback.size
                    activeBuffer.getOrNull(activeIdx)
                }
                
                if (screenRow == null) continue
                
                val yOffset = terminalPaddingPx + absRowIdx * charHeight - scrollY
                val cells = screenRow.cells
                
                var lastActiveCol = -1
                for (cIdx in cells.indices.reversed()) {
                    val cellText = cells[cIdx].text
                    if (cellText.isNotEmpty() && cellText != " " && cellText != "\u0000") {
                        lastActiveCol = cIdx
                        break
                    }
                }
                
                // Group adjacent identical styled characters to minimize draw calls
                var runStart = 0
                while (runStart < cells.size) {
                    val firstCell = cells.getOrNull(runStart) ?: continue
                    
                    val isFirstSel = selectionRange?.contains(absRowIdx, runStart) == true && runStart <= lastActiveCol
                    
                    var runEnd = runStart + 1
                    while (runEnd < cells.size) {
                        val nextCell = cells.getOrNull(runEnd) ?: break
                        val isNextSel = selectionRange?.contains(absRowIdx, runEnd) == true && runEnd <= lastActiveCol
                        
                        val stylesMatch = firstCell.fgColor == nextCell.fgColor &&
                                          firstCell.bgColor == nextCell.bgColor &&
                                          firstCell.isBold == nextCell.isBold &&
                                          firstCell.isItalic == nextCell.isItalic &&
                                          firstCell.isUnderline == nextCell.isUnderline &&
                                          firstCell.isReverse == nextCell.isReverse &&
                                          isFirstSel == isNextSel
                                          
                        if (!stylesMatch) break
                        runEnd++
                    }
                    
                    // Build the run text
                    val runSb = java.lang.StringBuilder()
                    for (k in runStart until runEnd) {
                        runSb.append(cells[k].text)
                    }
                    val runText = runSb.toString()
                    
                    // Draw this run
                    val runWidth = (runEnd - runStart) * charWidth
                    val rectLeft = terminalPaddingPx + runStart * charWidth
                    val rectTop = yOffset
                    val rectRight = rectLeft + runWidth
                    val rectBottom = yOffset + charHeight
                    
                    var fg = firstCell.fgColor
                    var bg = firstCell.bgColor
                    
                    if (firstCell.isReverse) {
                        val tmp = fg
                        fg = if (bg == Color.Unspecified) defaultBg else bg
                        bg = if (tmp == Color.Unspecified) defaultFg else tmp
                    }
                    
                    val finalFg = if (fg == Color.Unspecified) defaultFg else fg
                    val finalBg = if (bg == Color.Unspecified) Color.Transparent else bg
                    
                    // 1. Solid character background
                    if (finalBg != Color.Transparent) {
                        rectPaint.color = finalBg.toArgb()
                        drawContext.canvas.nativeCanvas.drawRect(rectLeft, rectTop, rectRight, rectBottom, rectPaint)
                    }
                    
                    // 2. Solid selection highlight background
                    if (isFirstSel) {
                        rectPaint.color = TerminalGreen.toArgb()
                        drawContext.canvas.nativeCanvas.drawRect(rectLeft, rectTop, rectRight, rectBottom, rectPaint)
                    }
                    
                    // 3. Character Glyphs drawing
                    textPaint.color = if (isFirstSel) {
                        TerminalBackground.toArgb()
                    } else {
                        finalFg.toArgb()
                    }
                    
                    textPaint.isFakeBoldText = firstCell.isBold
                    textPaint.textSkewX = if (firstCell.isItalic) -0.22f else 0f
                    
                    val textY = rectBottom - fontMetrics.bottom
                    drawContext.canvas.nativeCanvas.drawText(runText, rectLeft, textY, textPaint)
                    
                    // 4. Draw underline or extra decorations
                    if (firstCell.isUnderline) {
                        rectPaint.color = finalFg.toArgb()
                        val underlineY = rectBottom - 2f
                        drawContext.canvas.nativeCanvas.drawRect(rectLeft, underlineY, rectRight, underlineY + 1.5f, rectPaint)
                    }
                    
                    runStart = runEnd
                }
            }
            
            // Draw visual vertical scrollbar track on right side
            if (totalRows > viewportRows && scrollbarAlpha > 0f) {
                val scrollbarWidth = 4.dp.toPx()
                val scrollbarRightPadding = 4.dp.toPx()
                val trackX = canvasWidth - scrollbarWidth - scrollbarRightPadding
                
                val visibleFraction = viewportRows.toFloat() / totalRows
                val barHeight = (canvasHeight * visibleFraction).coerceAtLeast(32.dp.toPx())
                val maxBarTop = canvasHeight - barHeight
                val barTop = (scrollY / maxScrollY) * maxBarTop
                
                // Draw track background (very subtle translucent dark)
                rectPaint.color = Color.White.copy(alpha = 0.05f * scrollbarAlpha).toArgb()
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    trackX - 2.dp.toPx(), 4.dp.toPx(), trackX + scrollbarWidth + 2.dp.toPx(), canvasHeight - 4.dp.toPx(),
                    (scrollbarWidth + 4.dp.toPx()) / 2, (scrollbarWidth + 4.dp.toPx()) / 2, rectPaint
                )
                
                // Draw capsule thumb in beautiful neon TerminalGreen with animated opacity
                rectPaint.color = TerminalGreen.copy(alpha = scrollbarAlpha).toArgb()
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    trackX, barTop, trackX + scrollbarWidth, barTop + barHeight,
                    scrollbarWidth / 2, scrollbarWidth / 2, rectPaint
                )
            }
        }
        
        // Secondary Canvas solely for drawing the cursor to prevent full terminal redraws on blink
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasHeight = size.height
            if (charHeight <= 0f || charWidth <= 0f || snapshot == null) return@Canvas
            if (!renderState.isCursorVisible) return@Canvas
            
            val cursorAbsRow = renderState.cursorAbsRow
            val cursorCol = renderState.cursorCol
            
            val yOffset = terminalPaddingPx + cursorAbsRow * charHeight - scrollY
            // Only draw cursor if it's within the viewport
            if (yOffset > canvasHeight || yOffset + charHeight < 0) return@Canvas
            
            val rectLeft = terminalPaddingPx + cursorCol * charWidth
            val rectTop = yOffset
            val rectRight = rectLeft + charWidth
            val rectBottom = yOffset + charHeight
            
            val rectPaint = android.graphics.Paint().apply {
                style = android.graphics.Paint.Style.FILL
                color = TerminalGreen.toArgb()
            }
            
            val shouldDraw = if (isFocused) cursorBlinkState else true
            
            if (shouldDraw) {
                if (!isFocused) {
                    rectPaint.alpha = 127 // 50% opacity when unfocused
                }
                
                if (cursorStyle == "BLOCK") {
                    // Draw solid block cursor
                    drawContext.canvas.nativeCanvas.drawRect(rectLeft, rectTop, rectRight, rectBottom, rectPaint)
                    
                    // Invert text underneath
                    val screenRow = if (cursorAbsRow < scrollback.size) {
                        scrollback.getOrNull(cursorAbsRow)
                    } else {
                        val activeIdx = cursorAbsRow - scrollback.size
                        activeBuffer.getOrNull(activeIdx)
                    }
                    val cellText = screenRow?.cells?.getOrNull(cursorCol)?.text ?: " "
                    
                    if (cellText != " " && cellText.isNotEmpty()) {
                        textPaint.color = if (isFocused) Color.Black.toArgb() else Color.Black.copy(alpha = 0.5f).toArgb()
                        val textY = rectBottom - fontMetrics.bottom
                        drawContext.canvas.nativeCanvas.drawText(cellText, rectLeft, textY, textPaint)
                    }
                } else if (cursorStyle == "UNDERLINE") {
                    val underlineHeight = 2.dp.toPx()
                    val cursorUnderlineY = rectBottom - underlineHeight
                    drawContext.canvas.nativeCanvas.drawRect(rectLeft, cursorUnderlineY, rectRight, rectBottom, rectPaint)
                } else { // "BAR" (default) or fallback
                    val barWidth = 2.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawRect(rectLeft, rectTop, rectLeft + barWidth, rectBottom, rectPaint)
                }
            }
        }
        
        SelectionOverlay(
            scrollY = scrollY,
            selectionController = selectionController,
            charWidth = charWidth,
            charHeight = charHeight,
            maxScrollY = maxScrollY,
            onScrollBy = { amount ->
                val target = (scrollY + amount).coerceIn(0f, maxScrollY)
                scrollY = target
            },
            totalRows = totalRows,
            onSelectionChanged = onSelectionChanged,
            onCopy = {
                onCopy(it)
            },
            onShare = {
                onShare(it)
            },
            onPaste = {
                val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                if (clip.hasPrimaryClip() && clip.primaryClip != null && clip.primaryClip!!.itemCount > 0) {
                    val text = clip.primaryClip!!.getItemAt(0).text?.toString()
                    if (!text.isNullOrEmpty()) {
                        onCommandSubmit(text)
                    }
                }
            },
            onSelectAll = {
                if (totalRows > 0) {
                    selectionController.startSelection(0, 0)
                    selectionController.updateSelectionEnd(totalRows - 1, 200)
                    onSelectionChanged(selectionController.getRange())
                }
            },
            onCancel = {
                selectionController.clearSelection()
                onSelectionChanged(null)
            },
            viewportHeight = lastMeasuredHeight.toFloat()
        )
        
        val currentOnCommandSubmit by rememberUpdatedState(onCommandSubmit)
        val currentOnDebugInfo by rememberUpdatedState(onDebugInfo)
        val currentOnFocusChange by rememberUpdatedState(onFocusChange)

        AndroidView(
            factory = { context ->
                TerminalInputView(
                    context = context,
                    onKey = { typed: String ->
                        lastInputTime = System.currentTimeMillis()
                        val submitText = typed.replace('\n', '\r')
                        currentOnCommandSubmit(submitText)
                    },
                    debugLog = { msg ->
                        currentOnDebugInfo(msg)
                    }
                ).apply {
                    inputViewRef = this
                    TerminalFocusManager.setInputView(this)
                    setOnFocusChangeListener { _, hasFocus ->
                        TerminalFocusManager.setFocused(hasFocus)
                        currentOnFocusChange(hasFocus)
                    }
                }
            },
            modifier = Modifier.size(1.dp)
        )
    }
    
    val densityLocal = LocalDensity.current
    LaunchedEffect(currentFontSize, lastMeasuredWidth, lastMeasuredHeight) {
        if (charWidth > 0 && charHeight > 0 && lastMeasuredWidth > 0 && lastMeasuredHeight > 0) {
            val paddingTotalX = with(densityLocal) { 16.dp.toPx() }
            val paddingTotalY = with(densityLocal) { 16.dp.toPx() }
            val cols = ((lastMeasuredWidth - paddingTotalX) / charWidth).toInt().coerceAtLeast(10)
            val rows = ((lastMeasuredHeight - paddingTotalY) / charHeight).toInt().coerceAtLeast(5)
            onResize(rows, cols)
        }
    }
    
    LaunchedEffect(inputViewRef) {
        inputViewRef?.let {
            TerminalFocusManager.requestFocus(showIme = false)
        }
    }
}

private fun findWordBoundsAt(row: Int, col: Int, snapshot: ScreenSnapshot?): Pair<Int, Int>? {
    if (snapshot == null) return null
    val scrollback = snapshot.scrollback
    val activeBuffer = snapshot.activeBuffer
    val screenRow = if (row < scrollback.size) {
        scrollback.getOrNull(row)
    } else {
        val activeIdx = row - scrollback.size
        activeBuffer.getOrNull(activeIdx)
    } ?: return null

    val cells = screenRow.cells
    if (cells.isEmpty()) return null
    val colClamped = col.coerceIn(0, cells.size - 1)
    val textAtCol = cells[colClamped].text
    if (textAtCol.isBlank()) return null

    // Find left bound
    var left = colClamped
    while (left > 0) {
        val prevChar = cells[left - 1].text
        if (isWordChar(prevChar)) {
            left--
        } else {
            break
        }
    }

    // Find right bound
    var right = colClamped
    while (right < cells.size - 1) {
        val nextChar = cells[right + 1].text
        if (isWordChar(nextChar)) {
            right++
        } else {
            break
        }
    }

    return Pair(left, right)
}

private fun isWordChar(charStr: String): Boolean {
    if (charStr.isEmpty()) return false
    val c = charStr[0]
    return c.isLetterOrDigit() || c == '/' || c == '_' || c == '.' || c == '-' || c == '~' || c == '$' || c == ':' || c == '@'
}
