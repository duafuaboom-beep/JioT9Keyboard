package com.jiot9.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var keyLog: TextView

    private val imm get() = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        val scroll = ScrollView(this).apply {
            addView(root)
            isFocusableInTouchMode = true
        }
        setContentView(scroll)
        scroll.requestFocus() // so no text box grabs the remote keys at start

        root.addView(label("Jio T9 Keyboard", 24f))

        status = label("", 15f)
        root.addView(status)

        root.addView(button("1. Enable keyboard in Android settings") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        root.addView(button("2. Switch to Jio T9 Keyboard") { imm.showInputMethodPicker() })
        root.addView(button("Remote app buttons (Netflix, YouTube...)") {
            startActivity(Intent(this, ShortcutsActivity::class.java))
        })

        // key tester
        root.addView(label("\nKey tester", 18f))
        keyLog = label("Tap here, then press a remote button (works when no text box is focused).", 15f).apply {
            isFocusableInTouchMode = true
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        root.addView(keyLog)

        // master switch
        root.addView(label("\nSettings", 18f))
        root.addView(Switch(this).apply {
            text = "Remote number-key mapping enabled"
            isChecked = Prefs.enabled(this@MainActivity)
            setOnCheckedChangeListener { _, c -> Prefs.setEnabled(this@MainActivity, c) }
        })

        // remote action keys
        root.addView(label("\nRemote buttons for Backspace / Enter / Case / Symbols", 18f))
        val actions = listOf(
            Prefs.ACT_DEL to "Backspace",
            Prefs.ACT_ENTER to "Enter",
            Prefs.ACT_CASE to "Case (Abc/abc/ABC)",
            Prefs.ACT_SYMBOL to "Symbols"
        )
        for ((act, title) in actions) {
            val value = label(KeyEvent.keyCodeToString(Prefs.actionKey(this, act)), 13f)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(label(title, 15f).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(value)
            row.addView(button("Change") { learnKey(act, title, value) })
            root.addView(row)
        }

        // symbols list
        root.addView(label("\nSymbols list (Symbols button cycles through these)", 15f))
        root.addView(EditText(this).apply {
            setText(Prefs.symbols(this@MainActivity))
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    Prefs.setSymbols(this@MainActivity, s?.toString() ?: "")
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        })

        // multi-tap delay
        val delayLabel = label("", 15f)
        fun showDelay(ms: Int) { delayLabel.text = "\nMulti-tap delay: $ms ms" }
        showDelay(Prefs.delay(this))
        root.addView(delayLabel)
        root.addView(SeekBar(this).apply {
            max = 1700
            progress = Prefs.delay(this@MainActivity) - 300
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    showDelay(p + 300)
                    Prefs.setDelay(this@MainActivity, p + 300)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })

        // key mapping
        root.addView(label("\nKey mapping (letters each key cycles through; empty = normal digit; ␣ = space)", 15f))
        for (d in listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0)) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(label("Key $d", 16f).apply { width = dp(80) })
            row.addView(EditText(this).apply {
                setText(Prefs.mapping(this@MainActivity, d).replace(' ', '␣'))
                setSingleLine()
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) {
                        Prefs.setMapping(this@MainActivity, d, (s?.toString() ?: "").replace('␣', ' '))
                    }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
            })
            root.addView(row)
        }
        root.addView(button("Reset everything to default") {
            Prefs.resetMappings(this)
            Prefs.resetActionKeys(this)
            Prefs.resetSymbols(this)
            recreate()
        })

        // test box
        root.addView(label("\nTest typing", 18f))
        root.addView(EditText(this).apply { hint = "Tap here, then use your remote" })

        root.addView(label(
            "\nHow to type\n" +
            "- Press a number key repeatedly to cycle letters, then wait.\n" +
            "- Hold a number key to type the plain digit.\n" +
            "- Red = Backspace, Green = Enter, Blue = Case, Yellow = Symbols (default).\n" +
            "- Back, Home, OK and arrow keys are never changed.", 14f))
    }

    private fun learnKey(act: Int, title: String, valueView: TextView) {
        val blocked = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER
        )
        val dialog = AlertDialog.Builder(this)
            .setTitle("$title button")
            .setMessage("Now press the remote button you want to use.\n(Back, Home, OK, arrows and number keys can't be used.)")
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnKeyListener { d, keyCode, event ->
            val isDigit = keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ||
                    keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9
            if (event.action == KeyEvent.ACTION_DOWN && keyCode !in blocked && !isDigit) {
                Prefs.setActionKey(this, act, keyCode)
                valueView.text = KeyEvent.keyCodeToString(keyCode)
                d.dismiss()
                true
            } else {
                false
            }
        }
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        val enabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val current = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.startsWith(packageName) == true
        status.text = "Keyboard enabled: ${if (enabled) "YES" else "NO"}\n" +
                "Keyboard selected: ${if (current) "YES" else "NO"}"
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        keyLog.text = "Last key: ${KeyEvent.keyCodeToString(keyCode)} ($keyCode)\n" +
                "Device: ${event.device?.name ?: "unknown"}"
        return super.onKeyDown(keyCode, event)
    }

    private fun label(t: String, size: Float) = TextView(this).apply {
        text = t
        textSize = size
    }

    private fun button(t: String, onClick: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        setOnClickListener { onClick() }
    }
}
