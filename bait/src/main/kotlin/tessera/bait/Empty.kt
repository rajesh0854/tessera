package tessera.bait

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.view.accessibility.AccessibilityEvent

class EmptyActivity : Activity()
/** Is given the right to read the screen, and reads nothing. */
class EmptyService : AccessibilityService() { override fun onAccessibilityEvent(e: AccessibilityEvent?) {}; override fun onInterrupt() {} }
