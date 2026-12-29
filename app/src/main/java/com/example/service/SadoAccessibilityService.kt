package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.example.R
import com.example.SadoApplication
import com.example.data.db.TranscriptionEntity
import com.example.data.prefs.UserSettings
import com.example.engine.DictationStatus
import com.example.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Detects focused editable fields across any app (excluding passwords and itsabu TTS itself),
 * keeps the floating microphone bubble stable without flickering using a 2-second hide debounce
 * and soft-keyboard window detection (`TYPE_INPUT_METHOD`), and inserts recognized text at the
 * cursor with ACTION_SET_TEXT -> ACTION_PASTE -> clipboard + toast fallbacks.
 */
class SadoAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var bubbleManager: FloatingBubbleManager? = null
    private var currentSettings: UserSettings = UserSettings()
    private var lastFocusedNode: AccessibilityNodeInfo? = null
    private var pendingHideJob: Job? = null
    private var imeReceiverRegistered = false
    private val imeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (ImeVisibility.isVisible) {
                cancelPendingHide()
                bubbleManager?.hide()
            } else if (
                currentSettings.bubbleEnabled &&
                PermissionHelper.canDrawOverlays(this@SadoAccessibilityService)
            ) {
                evaluateBubbleVisibility()
            } else {
                cancelPendingHide()
                bubbleManager?.hide()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val filter = IntentFilter(ImeVisibility.ACTION_IME_VISIBILITY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(imeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(imeReceiver, filter)
        }
        imeReceiverRegistered = true
        val container = (application as SadoApplication).container

        bubbleManager = FloatingBubbleManager(
            context = this,
            onTapBubble = { handleBubbleTap() },
            onPositionSaved = { x, y ->
                scope.launch { container.preferencesManager.setBubblePosition(x, y) }
            },
            onTutorialDismissed = {
                scope.launch { container.preferencesManager.setBubbleTutorialShown(true) }
            },
        )

        scope.launch {
            container.preferencesManager.settings.collect { settings ->
                currentSettings = settings
                bubbleManager?.applyConfig(settings.bubbleSize, settings.bubblePosX, settings.bubblePosY)
                val hasOverlay = PermissionHelper.canDrawOverlays(this@SadoAccessibilityService)
                val hasMic = PermissionHelper.hasRecordAudio(this@SadoAccessibilityService)
                if (!settings.bubbleEnabled || !hasOverlay) {
                    cancelPendingHide()
                    bubbleManager?.destroy()
                    BubbleForegroundService.stop(this@SadoAccessibilityService)
                } else if (hasMic) {
                    BubbleForegroundService.start(this@SadoAccessibilityService, isRecording = false)
                }
            }
        }

        scope.launch {
            container.dictationSessionManager.state.collect { snapshot ->
                bubbleManager?.updateDictationState(snapshot)
                when (snapshot.status) {
                    is DictationStatus.MissingModel -> {
                        if (snapshot.activeSource == TranscriptionEntity.SOURCE_BUBBLE) {
                            Toast.makeText(
                                this@SadoAccessibilityService,
                                getString(R.string.bubble_no_model),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    is DictationStatus.MissingMicPermission -> {
                        if (snapshot.activeSource == TranscriptionEntity.SOURCE_BUBBLE) {
                            Toast.makeText(
                                this@SadoAccessibilityService,
                                getString(R.string.bubble_no_mic),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    is DictationStatus.NativeEngineMissing -> {
                        if (snapshot.activeSource == TranscriptionEntity.SOURCE_BUBBLE) {
                            Toast.makeText(
                                this@SadoAccessibilityService,
                                getString(R.string.native_load_failed_message),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                    is DictationStatus.Listening -> {
                        if (currentSettings.bubbleEnabled && PermissionHelper.hasRecordAudio(this@SadoAccessibilityService)) {
                            BubbleForegroundService.start(this@SadoAccessibilityService, isRecording = true)
                        }
                    }
                    is DictationStatus.Idle -> {
                        if (currentSettings.bubbleEnabled && PermissionHelper.hasRecordAudio(this@SadoAccessibilityService)) {
                            BubbleForegroundService.start(this@SadoAccessibilityService, isRecording = false)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (ImeVisibility.isVisible) {
            cancelPendingHide()
            bubbleManager?.hide()
            return
        }
        event ?: return
        if (!currentSettings.bubbleEnabled || !PermissionHelper.canDrawOverlays(this)) {
            cancelPendingHide()
            bubbleManager?.hide()
            return
        }

        val eventPkg = event.packageName?.toString().orEmpty()

        // Ignore events coming from our own overlay window / app UI.
        if (eventPkg == packageName) {
            // Only hide immediately when the user explicitly enters our main activity window.
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                val cls = event.className?.toString().orEmpty()
                if (cls.contains("MainActivity")) {
                    cancelPendingHide()
                    bubbleManager?.hide()
                }
            }
            return
        }

        // Ignore events coming from the soft keyboard window so typing never flickers the bubble.
        if (isKeyboardEvent(eventPkg, event.windowId)) {
            updateKeyboardBoundsAndKeepVisible()
            return
        }

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            -> evaluateBubbleVisibility()
            else -> Unit
        }
    }

    override fun onInterrupt() {
        cancelPendingHide()
        bubbleManager?.hide()
    }

    override fun onDestroy() {
        cancelPendingHide()
        if (imeReceiverRegistered) {
            runCatching { unregisterReceiver(imeReceiver) }
            imeReceiverRegistered = false
        }
        bubbleManager?.destroy()
        BubbleForegroundService.stop(this)
        scope.cancel()
        super.onDestroy()
    }

    private fun evaluateBubbleVisibility() {
        if (ImeVisibility.isVisible) {
            bubbleManager?.hide()
            return
        }
        val keyboardTopY = findSoftKeyboardTopY()
        val isKeyboardOpen = keyboardTopY != null
        bubbleManager?.updateKeyboardTop(keyboardTopY)

        val focusedEditable = findFocusedEditableInRoot()
        if (focusedEditable != null && !isPasswordField(focusedEditable)) {
            lastFocusedNode = focusedEditable
            showBubbleNow()
            return
        }

        // Keep bubble visible while the soft keyboard is open or while dictating.
        if (isKeyboardOpen || isDictating()) {
            showBubbleNow()
            return
        }

        // Debounce hiding: only hide if no editable field & no keyboard for 2 seconds.
        scheduleDebouncedHide()
    }

    private fun updateKeyboardBoundsAndKeepVisible() {
        val keyboardTopY = findSoftKeyboardTopY()
        bubbleManager?.updateKeyboardTop(keyboardTopY)
        if (keyboardTopY != null) {
            showBubbleNow()
        }
    }

    private fun showBubbleNow() {
        if (ImeVisibility.isVisible) {
            bubbleManager?.hide()
            return
        }
        cancelPendingHide()
        bubbleManager?.show(showTutorialIfFirstTime = !currentSettings.bubbleTutorialShown)
    }

    private fun scheduleDebouncedHide() {
        if (pendingHideJob?.isActive == true) return
        pendingHideJob = scope.launch {
            delay(HIDE_DEBOUNCE_MS)
            val kbOpen = findSoftKeyboardTopY() != null
            val focusedEditable = findFocusedEditableInRoot()
            if (!kbOpen && focusedEditable == null && !isDictating()) {
                bubbleManager?.hide()
            }
        }
    }

    private fun cancelPendingHide() {
        pendingHideJob?.cancel()
        pendingHideJob = null
    }

    private fun isKeyboardEvent(eventPackage: String, windowId: Int): Boolean {
        val defaultImePkg = runCatching {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')
        }.getOrNull()
        if (!defaultImePkg.isNullOrBlank() && eventPackage == defaultImePkg) {
            return true
        }
        return runCatching {
            windows?.any { win ->
                win.id == windowId && win.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
            } == true
        }.getOrDefault(false)
    }

    private fun findSoftKeyboardTopY(): Int? {
        return runCatching {
            val imeWindow = windows?.firstOrNull { win ->
                win.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
            } ?: return@runCatching null
            val rect = Rect()
            imeWindow.getBoundsInScreen(rect)
            if (rect.height() > 0) rect.top else null
        }.getOrNull()
    }

    private fun handleBubbleTap() {
        val container = (application as SadoApplication).container
        container.dictationSessionManager.startOrStop(
            source = TranscriptionEntity.SOURCE_BUBBLE,
            onFinalResult = { text -> insertTextIntoFocusedNode(text) },
        )
    }

    private fun isDictating(): Boolean {
        val status = (application as SadoApplication).container.dictationSessionManager.state.value.status
        return status is DictationStatus.Listening || status is DictationStatus.Processing
    }

    private fun findFocusedEditableInRoot(): AccessibilityNodeInfo? {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        val focused = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
            ?: return null
        return if (isEditableField(focused)) focused else null
    }

    private fun isEditableField(node: AccessibilityNodeInfo): Boolean {
        if (node.isEditable) return true
        val cls = node.className?.toString().orEmpty()
        if (cls.contains("EditText", ignoreCase = true) ||
            cls.contains("AutoCompleteTextView", ignoreCase = true)
        ) {
            return true
        }
        return node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
    }

    private fun isPasswordField(node: AccessibilityNodeInfo): Boolean {
        if (node.isPassword) return true
        val variation = node.inputType and InputType.TYPE_MASK_VARIATION
        return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    private fun insertTextIntoFocusedNode(recognizedText: String) {
        if (recognizedText.isBlank()) return
        val target = findFocusedEditableInRoot() ?: lastFocusedNode
        if (target == null) {
            copyAndToastFallback(recognizedText)
            return
        }

        val existingText = target.text?.toString().orEmpty()
        val hintText = target.hintText?.toString().orEmpty()
        val safeExisting = if (target.isShowingHintText || existingText == hintText) "" else existingText

        val rawStart = target.textSelectionStart
        val rawEnd = target.textSelectionEnd
        val selStart = if (rawStart in 0..safeExisting.length) rawStart else safeExisting.length
        val selEnd = if (rawEnd in selStart..safeExisting.length) rawEnd else selStart

        val needsLeadingSpace = selStart > 0 &&
            !safeExisting[selStart - 1].isWhitespace() &&
            recognizedText.first().isLetterOrDigit()
        val insertChunk = if (needsLeadingSpace) " $recognizedText" else recognizedText

        val updated = buildString {
            append(safeExisting.substring(0, selStart))
            append(insertChunk)
            append(safeExisting.substring(selEnd))
        }

        val setArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated)
        }
        val setSuccess = runCatching {
            target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
        }.getOrDefault(false)

        if (setSuccess) {
            val newCursor = selStart + insertChunk.length
            val selArgs = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, newCursor)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, newCursor)
            }
            runCatching { target.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs) }
            return
        }

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val previousClip = runCatching { clipboard.primaryClip }.getOrNull()
        clipboard.setPrimaryClip(ClipData.newPlainText("itsabu_tts_dictation", insertChunk))

        val pasteSuccess = runCatching {
            target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }.getOrDefault(false)

        if (pasteSuccess) {
            scope.launch {
                delay(650L)
                if (previousClip != null) {
                    runCatching { clipboard.setPrimaryClip(previousClip) }
                }
            }
            return
        }

        copyAndToastFallback(recognizedText)
    }

    private fun copyAndToastFallback(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("itsabu_tts_dictation", text))
        val preview = if (text.length > 64) "${text.take(64)}…" else text
        Toast.makeText(
            this,
            getString(R.string.bubble_fallback_copied, preview),
            Toast.LENGTH_LONG,
        ).show()
    }

    companion object {
        private const val HIDE_DEBOUNCE_MS = 2_000L
    }
}
