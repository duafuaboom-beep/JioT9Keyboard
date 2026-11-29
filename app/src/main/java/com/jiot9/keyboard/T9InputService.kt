package com.jiot9.keyboard

import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class T9InputService : InputMethodService() {

    private val handler = Handler(Looper.getMainLooper())

    // multi-tap state
    private var pendingDigit = -1
    private var pendingIndex = 0
    private var pendingUpper = false

    // long-press state (long press = type the plain digit)
    private var heldDigit = -1
    private var longPressFired = false

    // keys whose DOWN we consumed, so we also consume their UP
    private val consumedKeys = HashSet<Int>()

    // numeric / phone fields (and no-edit fields): let digits through untouched
    private var passThrough = false

    private var statusView: TextView? = null

    private val commitRunnable = Runnable { finishPending() }
    private val longPressRunnable = Runnable {
        if (heldDigit >= 0) {
            longPressFired = true
            finishPending()
            currentInputConnection?.commitText(heldDigit.toString(), 1)
        }
    }

    // ---------- lifecycle ----------

    override fun onCreateInputView(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 16, 24, 16)
            setBackgroundColor(Color.parseColor("#222222"))
        }
        val tv = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btn = Button(this).apply {
            text = "Switch keyboard"
            isAllCaps = false
            setOnClickListener {
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            }
        }
        row.addView(tv)
        row.addView(btn)
        statusView = tv
        updateStatus()
        return row
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        resetState()
        val cls = (attribute?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        passThrough = cls == InputType.TYPE_NULL ||
                cls == InputType.TYPE_CLASS_NUMBER ||
                cls == InputType.TYPE_CLASS_PHONE ||
                cls == InputType.TYPE_CLASS_DATETIME
        updateStatus()
    }

    override fun onFinishInput() {
        finishPending()
        resetState()
        super.onFinishInput()
    }

    private fun resetState() {
        handler.removeCallbacks(commitRunnable)
        handler.removeCallbacks(longPressRunnable)
        pendingDigit = -1
        heldDigit = -1
        longPressFired = false
        consumedKeys.clear()
    }

    // ---------- hardware key handling ----------

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val ic = currentInputConnection
        if (ic == null || !Prefs.enabled(this)) {
            return super.onKeyDown(keyCode, event)
        }
        // never touch shortcuts like Ctrl+C, Alt+Tab, Shift+digit
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed || event.isShiftPressed) {
            finishPending()
            return super.onKeyDown(keyCode, event)
        }

        // remote buttons chosen for Backspace / Enter / Case
        val act = Prefs.actionFor(this, keyCode)
        if (act != Prefs.ACT_NONE) {
            consumedKeys.add(keyCode)
            when (act) {
                Prefs.ACT_DEL -> doBackspace()
                Prefs.ACT_ENTER -> if (event.repeatCount == 0) doEnter()
                Prefs.ACT_CASE -> if (event.repeatCount == 0) cycleCase()
            }
            return true
        }

        if (passThrough) {
            return super.onKeyDown(keyCode, event)
        }

        val digit = digitFor(keyCode)
        if (digit != null && Prefs.mapping(this, digit).isNotEmpty()) {
            if (event.repeatCount == 0) {
                handler.removeCallbacks(longPressRunnable)
                heldDigit = digit
                longPressFired = false
                handler.postDelayed(longPressRunnable, LONG_PRESS_MS)
            }
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_POUND || keyCode == KeyEvent.KEYCODE_CAPS_LOCK) {
            if (event.repeatCount == 0) cycleCase()
            consumedKeys.add(keyCode)
            return true
        }

        if (keyCode == KeyEvent.KEYCODE_DEL && pendingDigit >= 0) {
            // backspace while a letter is still pending: cancel that letter
            if (event.repeatCount == 0) cancelPending()
            consumedKeys.add(keyCode)
            return true
        }

        // Everything else (Back, Home, OK, arrows, Enter, Space, normal Backspace...)
        // is NOT consumed: we only commit the pending letter, then let Android handle it.
        finishPending()
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val digit = digitFor(keyCode)
        if (digit != null && digit == heldDigit) {
            handler.removeCallbacks(longPressRunnable)
            val wasLong = longPressFired
            heldDigit = -1
            longPressFired = false
            if (!wasLong) tap(digit)
            return true
        }
        if (consumedKeys.remove(keyCode)) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun digitFor(k: Int): Int? = when (k) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> k - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> k - KeyEvent.KEYCODE_NUMPAD_0
        else -> null
    }

    // ---------- Backspace / Enter ----------

    private fun doBackspace() {
        if (pendingDigit >= 0) {
            cancelPending()
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }

    private fun doEnter() {
        finishPending()
        val ei = currentInputEditorInfo
        val ic = currentInputConnection
        if (ei == null || ic == null) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            return
        }
        val imeAction = ei.imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noEnterAction &&
            imeAction != EditorInfo.IME_ACTION_NONE &&
            imeAction != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(imeAction)   // Search / Go / Done / Send
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)  // new line
        }
    }

    // ---------- multi-tap engine ----------

    private fun tap(digit: Int) {
        val ic = currentInputConnection ?: return
        val chars = Prefs.mapping(this, digit)
        if (chars.isEmpty()) return

        // single-character mapping (e.g. Space) is committed immediately
        if (chars.length == 1) {
            finishPending()
            val c = chars[0]
            val out = if (c.isLetter()) applyCase(c, decideUpper(ic)) else c
            ic.commitText(out.toString(), 1)
            return
        }

        if (pendingDigit == digit) {
            pendingIndex = (pendingIndex + 1) % chars.length
        } else {
            finishPending()
            pendingDigit = digit
            pendingIndex = 0
            pendingUpper = decideUpper(ic)
        }
        val ch = chars[pendingIndex % chars.length]
        ic.setComposingText(applyCase(ch, pendingUpper).toString(), 1)

        handler.removeCallbacks(commitRunnable)
        handler.postDelayed(commitRunnable, Prefs.delay(this).toLong())
    }

    private fun finishPending() {
        handler.removeCallbacks(commitRunnable)
        if (pendingDigit >= 0) {
            currentInputConnection?.finishComposingText()
            pendingDigit = -1
        }
    }

    private fun cancelPending() {
        handler.removeCallbacks(commitRunnable)
        currentInputConnection?.apply {
            setComposingText("", 1)
            finishComposingText()
        }
        pendingDigit = -1
    }

    // ---------- case handling ----------

    private fun applyCase(c: Char, upper: Boolean): Char =
        if (!c.isLetter()) c else if (upper) c.uppercaseChar() else c.lowercaseChar()

    private fun decideUpper(ic: InputConnection): Boolean = when (Prefs.caseMode(this)) {
        Prefs.CASE_UPPER -> true
        Prefs.CASE_LOWER -> false
        else -> shouldAutoCap(ic)
    }

    private fun shouldAutoCap(ic: InputConnection): Boolean {
        val before = ic.getTextBeforeCursor(4, 0)?.toString() ?: ""
        if (before.isEmpty() || before.endsWith("\n")) return true
        val trimmed = before.trimEnd()
        return trimmed.length < before.length && trimmed.isNotEmpty() && trimmed.last() in ".!?"
    }

    private fun cycleCase() {
        finishPending()
        val next = (Prefs.caseMode(this) + 1) % 3
        Prefs.setCaseMode(this, next)
        updateStatus()
        Toast.makeText(this, caseLabel(), Toast.LENGTH_SHORT).show()
    }

    private fun caseLabel() = when (Prefs.caseMode(this)) {
        Prefs.CASE_LOWER -> "abc"
        Prefs.CASE_UPPER -> "ABC"
        else -> "Abc (auto capital)"
    }

    private fun updateStatus() {
        statusView?.text = "Jio T9  |  case: ${caseLabel()}"
    }

    companion object {
        private const val LONG_PRESS_MS = 600L
    }
}
