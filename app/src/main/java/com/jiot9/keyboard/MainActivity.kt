package com.jiot9.keyboard

import android.app.Activity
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
        root.addView(button("Reset mapping to default") {
            Prefs.resetMappings(this)
            recreate()
        })

        // test box
        root.addView(label("\nTest typing", 18f))
        root.addView(EditText(this).apply { hint = "Tap here, then use your remote" })

        root.addView(label(
            "\nHow to type\n" +
            "- Press a number key repeatedly to cycle letters, then wait.\n" +
            "- Hold a number key to type the plain digit.\n" +
            "- # cycles Abc / abc / ABC.\n" +
            "- Back, Home, OK and arrow keys are never changed.", 14f))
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
