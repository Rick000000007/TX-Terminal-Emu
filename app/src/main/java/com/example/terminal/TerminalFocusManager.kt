package com.example.terminal

import android.content.Context
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object TerminalFocusManager {
    private const val TAG = "TerminalFocus"
    private val _terminalFocused = MutableStateFlow(false)
    val terminalFocused: StateFlow<Boolean> = _terminalFocused
    
    private var inputView: View? = null
    var wasImeVisible: Boolean = false
    var wasFocused: Boolean = true

    fun setInputView(view: View) {
        inputView = view
    }

    fun setFocused(focused: Boolean) {
        _terminalFocused.value = focused
        if (focused) {
            wasFocused = true
        }
        Log.d(TAG, "[HAS_FOCUS=$focused]")
    }

    fun requestFocus(showIme: Boolean = true) {
        Log.d(TAG, "[REQUEST_FOCUS]")
        inputView?.let { view ->
            view.requestFocus()
            if (showIme) {
                val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                Log.d(TAG, "[SHOW_SOFT_INPUT]")
                imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    fun clearFocus() {
        wasFocused = false
        inputView?.let { view ->
            view.clearFocus()
            val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
            _terminalFocused.value = false
        }
    }
}
