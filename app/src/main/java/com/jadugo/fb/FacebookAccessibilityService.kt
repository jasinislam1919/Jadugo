package com.jadugo.fb

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Privacy-limited helper: observes only which approved Facebook package became active.
 * It does not inspect node text, retrieve the view hierarchy, or click UI controls.
 */
class FacebookAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName != FACEBOOK_PACKAGE && packageName != FACEBOOK_LITE_PACKAGE) return
        getSharedPreferences("jadugo_fb_store", MODE_PRIVATE)
            .edit()
            .putString("last_facebook_app", packageName)
            .putLong("last_facebook_seen_at", System.currentTimeMillis())
            .apply()
    }

    override fun onInterrupt() = Unit
}