package com.jiot9.keyboard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class RemoteKeyService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (Shortcuts.learning) return false
        val id = Shortcuts.idFor(event)
        if (id == 0) return false
        val pkg = Shortcuts.packageForKey(this, id) ?: return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) launch(pkg)
        return true // only buttons you configured are taken; everything else is untouched
    }

    private fun launch(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Toast.makeText(this, "App not found", Toast.LENGTH_SHORT).show()
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }
}
