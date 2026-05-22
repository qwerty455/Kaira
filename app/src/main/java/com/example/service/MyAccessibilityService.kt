package com.example.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.model.AutomationCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class MyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "Accessibility Service Connected")
        _isServiceConnected.value = true
        instance = this
        addLog("Accessibility Service started and connected successfully.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // We listen to changes on screen, but do not need to act synchronously on events.
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility Service Interrupted")
        _isServiceConnected.value = false
        instance = null
        addLog("Accessibility Service interrupted.")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "Accessibility Service Destroyed")
        _isServiceConnected.value = false
        instance = null
        addLog("Accessibility Service stopped.")
    }

    /**
     * Executes a series of structured commands sequentially with appropriate delays in a background coroutine.
     */
    fun executeCommands(
        commands: List<AutomationCommand>,
        onProgressUpdate: (String) -> Unit,
        onFinished: (Boolean, String?) -> Unit
    ) {
        serviceScope.launch(Dispatchers.Main) {
            try {
                addLog("Starting execution of ${commands.size} commands...")
                onProgressUpdate("Starting automation...")

                for ((index, cmd) in commands.withIndex()) {
                    val progressMsg = "[${index + 1}/${commands.size}] Executing: ${cmd.action} (${cmd.param})"
                    addLog(progressMsg)
                    onProgressUpdate(progressMsg)

                    val result = when (cmd.action.uppercase()) {
                        "OPEN_APP" -> openApp(cmd.param)
                        "CLICK" -> clickNodeByText(cmd.param)
                        "TYPE" -> typeTextInFocusedField(cmd.param)
                        "SCROLL_DOWN" -> scrollScreen(true)
                        "SCROLL_UP" -> scrollScreen(false)
                        "WAIT" -> {
                            val delayMs = cmd.param.toLongOrNull() ?: 1500L
                            addLog("Pausing for ${delayMs}ms...")
                            delay(delayMs)
                            true
                        }
                        "GLOBAL_BACK" -> {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            true
                        }
                        "GLOBAL_HOME" -> {
                            performGlobalAction(GLOBAL_ACTION_HOME)
                            true
                        }
                        else -> {
                            addLog("Unknown command action: ${cmd.action}")
                            false
                        }
                    }

                    if (!result) {
                        val errMsg = "Action failed: ${cmd.action} (${cmd.param})"
                        addLog(errMsg)
                        onFinished(false, errMsg)
                        return@launch
                    }

                    // Default short delay between actions to allow screen UI layout updates
                    delay(800)
                }

                addLog("Execution complete!")
                onProgressUpdate("Automation complete successfully!")
                onFinished(true, null)

            } catch (e: Exception) {
                val err = "Error in automation loop: ${e.message}"
                addLog(err)
                onFinished(false, err)
            }
        }
    }

    private fun openApp(packageName: String): Boolean {
        addLog("Attempting to launch app package: $packageName")
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            addLog("App launched successfully.")
            true
        } else {
            addLog("Could not find launch intent for package: $packageName")
            // Try fallback: launch general intent search on Play Store or search visually (fail for now)
            false
        }
    }

    private fun clickNodeByText(text: String): Boolean {
        if (text.isEmpty()) {
            addLog("Click action failed: Target text is empty.")
            return false
        }
        addLog("Searching screen for text or element to click: '$text'")
        val root = rootInActiveWindow
        if (root == null) {
            addLog("Active screen contents not accessible (root is null).")
            return false
        }

        val clickableNode = findNodeByTextRecursive(root, text)
        return if (clickableNode != null) {
            val success = clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            addLog("Click action performed on '${clickableNode.text ?: clickableNode.contentDescription ?: text}': $success")
            clickableNode.recycle()
            success
        } else {
            addLog("Could not find any clickable node with text/desc containing '$text'")
            false
        }
    }

    private fun typeTextInFocusedField(text: String): Boolean {
        addLog("Searching screen for editable field to type: '$text'")
        val root = rootInActiveWindow
        if (root == null) {
            addLog("Active screen contents not accessible (root is null).")
            return false
        }

        val editableNode = findEditableNodeRecursive(root)
        return if (editableNode != null) {
            val args = Bundle()
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            val success = editableNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            addLog("Typing performed successfully: $success")
            editableNode.recycle()
            success
        } else {
            addLog("No editable text fields found on current screen.")
            false
        }
    }

    private fun scrollScreen(down: Boolean): Boolean {
        val root = rootInActiveWindow
        if (root == null) {
            addLog("Root view is null, cannot scroll.")
            return false
        }

        val scrollNode = findScrollableNodeRecursive(root)
        return if (scrollNode != null) {
            val action = if (down) {
                addLog("Scrolling down...")
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                addLog("Scrolling up...")
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            val success = scrollNode.performAction(action)
            addLog("Scroll result: $success")
            scrollNode.recycle()
            success
        } else {
            addLog("No scrollable container found on screen.")
            false
        }
    }

    // --- Recursive Node Tree Navigation Helpers ---

    private fun findNodeByTextRecursive(node: AccessibilityNodeInfo?, targetText: String): AccessibilityNodeInfo? {
        if (node == null) return null

        val textVal = node.text?.toString() ?: ""
        val descVal = node.contentDescription?.toString() ?: ""

        if (textVal.contains(targetText, ignoreCase = true) || descVal.contains(targetText, ignoreCase = true)) {
            if (node.isClickable) {
                return node
            }
            // Sibling/parent might be clickable
            var parentNode = node.parent
            while (parentNode != null) {
                if (parentNode.isClickable) {
                    return parentNode
                }
                parentNode = parentNode.parent
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeByTextRecursive(child, targetText)
            if (found != null) {
                return found
            }
        }
        return null
    }

    private fun findEditableNodeRecursive(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null

        // Check if node is an EditText or has input capabilities
        val isEditText = node.className?.contains("EditText", ignoreCase = true) == true
        if (isEditText || (node.isFocused && node.text != null)) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findEditableNodeRecursive(child)
            if (found != null) {
                return found
            }
        }
        return null
    }

    private fun findScrollableNodeRecursive(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null

        if (node.isScrollable) {
            return node
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollableNodeRecursive(child)
            if (found != null) {
                return found
            }
        }
        return null
    }

    companion object {
        private const val TAG = "MyAccessibility"

        @SuppressLint("StaticFieldLeak")
        @Volatile
        var instance: MyAccessibilityService? = null
            private set

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected = _isServiceConnected.asStateFlow()

        private val _logFlow = MutableSharedFlow<String>(replay = 20)
        val logFlow = _logFlow.asSharedFlow()

        private val serviceScope = CoroutineScope(Dispatchers.Main)

        fun addLog(message: String) {
            Log.d(TAG, "[LOG] $message")
            _logFlow.tryEmit(message)
        }
    }
}
