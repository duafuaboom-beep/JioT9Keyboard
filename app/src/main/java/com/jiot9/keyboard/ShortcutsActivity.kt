package com.jiot9.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

object Shortcuts {
    @Volatile var learning = false

    class Item(var key: Int, var pkg: String)

    private fun sp(c: Context) = c.getSharedPreferences("jio_t9", Context.MODE_PRIVATE)

    // normal keys use their keycode; unknown keys use the negative scan code
    fun idFor(e: KeyEvent): Int =
        if (e.keyCode != KeyEvent.KEYCODE_UNKNOWN) e.keyCode
        else if (e.scanCode != 0) -e.scanCode
        else 0

    fun keyLabel(id: Int): String = when {
        id == 0 -> "not set"
        id > 0 -> KeyEvent.keyCodeToString(id)
        else -> "scan code ${-id}"
    }

    fun load(c: Context): MutableList<Item> {
        val s = sp(c).getString("sc_list", null) ?: return mutableListOf()
        val out = mutableListOf<Item>()
        for (line in s.split("\n")) {
            if (line.isBlank()) continue
            val parts = line.split("|")
            val k = parts[0].toIntOrNull() ?: continue
            out.add(Item(k, if (parts.size > 1) parts[1] else ""))
        }
        return out
    }

    fun save(c: Context, items: List<Item>) {
        sp(c).edit()
            .putString("sc_list", items.joinToString("\n") { "${it.key}|${it.pkg}" })
            .apply()
    }

    fun packageForKey(c: Context, id: Int): String? =
        load(c).firstOrNull { it.key == id && it.pkg.isNotEmpty() }?.pkg
}

class ShortcutsActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var listBox: LinearLayout
    private var items = mutableListOf<Shortcuts.Item>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        setContentView(ScrollView(this).apply { addView(root) })

        root.addView(label("Remote app buttons", 22f))
        root.addView(label("Make any remote button open any app. Add as many shortcuts as you like.", 14f))
        status = label("", 15f)
        root.addView(status)

        root.addView(button("1. Turn on Jio T9 in Accessibility settings") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        root.addView(label(
            "If the switch is greyed out: Settings > Apps > Jio T9 Keyboard > three dots (top right) > Allow restricted settings. Then try again.", 13f))

        root.addView(label("\n2. Add your shortcuts", 17f))
        root.addView(button("+ Add shortcut") { addShortcut() })

        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listBox)

        root.addView(button("Delete all shortcuts") {
            items.clear()
            Shortcuts.save(this, items)
            render()
        })

        items = Shortcuts.load(this)
        render()
    }

    override fun onResume() {
        super.onResume()
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        status.text = "App buttons service: ${if (enabled.contains(packageName)) "ON" else "OFF"}"
    }

    private fun render() {
        listBox.removeAllViews()
        if (items.isEmpty()) {
            listBox.addView(label("\nNo shortcuts yet. Tap + Add shortcut.", 14f))
            return
        }
        items.forEachIndexed { i, item ->
            listBox.addView(label("\nShortcut ${i + 1}", 17f))
            listBox.addView(label("Button: " + Shortcuts.keyLabel(item.key), 14f))
            listBox.addView(label("App: " + (if (item.pkg.isEmpty()) "not set" else appLabel(item.pkg)), 14f))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(button("Change button") {
                learnButton { key ->
                    assignKey(item, key)
                    Shortcuts.save(this, items)
                    render()
                }
            })
            row.addView(button("Change app") {
                chooseApp { pkg ->
                    item.pkg = pkg
                    Shortcuts.save(this, items)
                    render()
                }
            })
            row.addView(button("Delete") {
                items.remove(item)
                Shortcuts.save(this, items)
                render()
            })
            listBox.addView(row)
        }
    }

    private fun assignKey(item: Shortcuts.Item, key: Int) {
        for (o in items) if (o !== item && o.key == key) o.key = 0
        item.key = key
    }

    private fun addShortcut() {
        learnButton { key ->
            chooseApp { pkg ->
                val item = Shortcuts.Item(0, pkg)
                items.add(item)
                assignKey(item, key)
                Shortcuts.save(this, items)
                render()
            }
        }
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    private fun learnButton(onKey: (Int) -> Unit) {
        val blocked = setOf(
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH,
            KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER
        )
        Shortcuts.learning = true
        val dialog = AlertDialog.Builder(this)
            .setTitle("Press a remote button")
            .setMessage("Now press the remote button you want to use.\n(Back, Home, OK, arrows and number keys can't be used.)")
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnDismissListener { Shortcuts.learning = false }
        dialog.setOnKeyListener { d, keyCode, event ->
            val id = Shortcuts.idFor(event)
            val isDigit = keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 ||
                    keyCode in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9
            if (event.action == KeyEvent.ACTION_DOWN && id != 0 && keyCode !in blocked && !isDigit) {
                if (Prefs.actionFor(this, keyCode) != Prefs.ACT_NONE) {
                    Toast.makeText(this, "That button is already used for Backspace/Enter/Case/Symbols", Toast.LENGTH_LONG).show()
                } else {
                    d.dismiss()
                    onKey(id)
                }
                true
            } else {
                false
            }
        }
        dialog.show()
    }

    private fun chooseApp(onApp: (String) -> Unit) {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        val names = apps.map { it.loadLabel(pm).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose app")
            .setItems(names) { _, which -> onApp(apps[which].activityInfo.packageName) }
            .setNegativeButton("Cancel", null)
            .show()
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
