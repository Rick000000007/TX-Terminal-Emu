package com.example.terminal

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size

class LeftHandleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply {
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                startAngleDegrees = 0f, // Right
                sweepAngleDegrees = 270f, // Right -> Bottom -> Left -> Top
                forceMoveTo = false
            )
            lineTo(size.width, 0f) // Point to Top-Right
            close()
        }
        return Outline.Generic(path)
    }
}

class RightHandleShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path().apply {
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                startAngleDegrees = 270f, // Top
                sweepAngleDegrees = 270f, // Top -> Right -> Bottom -> Left
                forceMoveTo = false
            )
            lineTo(0f, 0f) // Point to Top-Left
            close()
        }
        return Outline.Generic(path)
    }
}

fun triggerHapticFeedback(context: Context) {
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(20)
            }
        }
    } catch (e: Exception) {
        // Ignore
    }
}

@Composable
fun SelectionOverlay(
    scrollY: Float,
    selectionController: SelectionController,
    charWidth: Float,
    charHeight: Float,
    maxScrollY: Float,
    onScrollBy: (Float) -> Unit,
    totalRows: Int,
    onSelectionChanged: (SelectionRange?) -> Unit,
    onCopy: (SelectionRange) -> Unit,
    onShare: (SelectionRange) -> Unit,
    onPaste: () -> Unit,
    onSelectAll: () -> Unit,
    onCancel: () -> Unit,
    viewportHeight: Float
) {
    if (!selectionController.isActive) return
    val range = selectionController.getRange() ?: return
    
    val context = LocalContext.current
    
    var isDraggingStart by remember { mutableStateOf(false) }
    var isDraggingEnd by remember { mutableStateOf(false) }
    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }
    
    val terminalPaddingPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    
    fun updateSelection(absX: Float, screenY: Float, isStart: Boolean) {
        if (charHeight <= 0f || charWidth <= 0f) return
        val targetY = (scrollY + screenY - terminalPaddingPx).coerceIn(0f, totalRows * charHeight)
        val targetRow = (targetY / charHeight).toInt().coerceIn(0, totalRows - 1)
        val col = ((absX - terminalPaddingPx) / charWidth).toInt().coerceIn(0, 200)
        
        if (isStart) {
            selectionController.updateSelectionStart(targetRow, col)
        } else {
            selectionController.updateSelectionEnd(targetRow, col)
        }
        onSelectionChanged(selectionController.getRange())
    }

    // Auto scroll logic when dragging near edge
    LaunchedEffect(isDraggingStart, isDraggingEnd) {
        while (isDraggingStart || isDraggingEnd) {
            var scrollAmount = 0f
            val threshold = 100f // pixels
            if (dragY < threshold) {
                scrollAmount = -((threshold - dragY) / threshold) * 30f
            } else if (dragY > (viewportHeight - threshold)) {
                val bottomThreshold = viewportHeight - threshold
                scrollAmount = ((dragY - bottomThreshold) / threshold).coerceAtMost(1f) * 30f
            }
            
            if (scrollAmount != 0f) {
                onScrollBy(scrollAmount)
                updateSelection(dragX, dragY, isDraggingStart)
            }
            kotlinx.coroutines.delay(16)
        }
    }
    
    val startY = (terminalPaddingPx + (range.start.row * charHeight - scrollY)).toInt()
    val endY = (terminalPaddingPx + (range.end.row * charHeight - scrollY)).toInt()
    
    val startX = (terminalPaddingPx + (range.start.col * charWidth)).toInt()
    val endX = (terminalPaddingPx + ((range.end.col + 1) * charWidth)).toInt()
    
    val handleColor = Color(0xFF4DB6AC)
    
    Box(modifier = Modifier.fillMaxSize()) {
        // Toolbar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
                .background(Color(0xEE222222), RoundedCornerShape(8.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextButton(onClick = { onCopy(range) }) {
                Text("COPY", color = Color.White)
            }
            val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
            if (clipboardManager.hasText()) {
                TextButton(onClick = { 
                    onPaste()
                    onCancel() // close overlay
                }) {
                    Text("PASTE", color = Color.White)
                }
            }
            TextButton(onClick = { onShare(range) }) {
                Text("SHARE", color = Color.White)
            }
            TextButton(onClick = { onSelectAll() }) {
                Text("SELECT ALL", color = Color.White)
            }
            TextButton(onClick = { onCancel() }) {
                Text("CANCEL", color = Color.White)
            }
        }

        // Start Handle
        Box(
            modifier = Modifier
                .offset { IntOffset(startX - 32.dp.roundToPx(), startY + charHeight.toInt() - 16.dp.roundToPx()) }
                .size(48.dp)
                .pointerInput(Unit) {
                    var currentDragX = 0f
                    var currentDragY = 0f
                    detectDragGestures(
                        onDragStart = { 
                            triggerHapticFeedback(context) 
                            isDraggingStart = true
                            currentDragX = startX.toFloat()
                            currentDragY = startY.toFloat()
                        },
                        onDragEnd = { isDraggingStart = false },
                        onDragCancel = { isDraggingStart = false },
                        onDrag = { change, dragAmount ->
                            currentDragX += dragAmount.x
                            currentDragY += dragAmount.y
                            dragX = currentDragX
                            dragY = currentDragY
                            updateSelection(currentDragX, currentDragY, true)
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(16.dp)
                    .background(handleColor, LeftHandleShape())
            )
        }

        // End Handle
        Box(
            modifier = Modifier
                .offset { IntOffset(endX - 16.dp.roundToPx(), endY + charHeight.toInt() - 16.dp.roundToPx()) }
                .size(48.dp)
                .pointerInput(Unit) {
                    var currentDragX = 0f
                    var currentDragY = 0f
                    detectDragGestures(
                        onDragStart = { 
                            triggerHapticFeedback(context) 
                            isDraggingEnd = true
                            currentDragX = endX.toFloat()
                            currentDragY = endY.toFloat()
                        },
                        onDragEnd = { isDraggingEnd = false },
                        onDragCancel = { isDraggingEnd = false },
                        onDrag = { change, dragAmount ->
                            currentDragX += dragAmount.x
                            currentDragY += dragAmount.y
                            dragX = currentDragX
                            dragY = currentDragY
                            updateSelection(currentDragX, currentDragY, false)
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(16.dp)
                    .background(handleColor, RightHandleShape())
            )
        }
    }
}
