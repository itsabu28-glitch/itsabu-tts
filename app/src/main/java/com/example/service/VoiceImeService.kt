package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import com.example.SadoApplication
import com.example.engine.DictationSnapshot
import com.example.engine.DictationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Offline voice keyboard backed by the existing dictation session manager. */
class VoiceImeService : InputMethodService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dictation by lazy { (application as SadoApplication).container.dictationSessionManager }

    private lateinit var statusView: TextView
    private lateinit var partialView: TextView
    private lateinit var micButton: Button
    private lateinit var permissionButton: Button

    @Volatile private var panelActive = false
    @Volatile private var allowCommit = false
    private var imeSessionRequested = false
    private var stateJob: kotlinx.coroutines.Job? = null

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(0xFFF5F6FA.toInt())
        }
        statusView = TextView(this).apply {
            text = getString(R.string.ime_status_ready)
            textSize = 13f
            setTextColor(0xFF455066.toInt())
            gravity = Gravity.CENTER
        }
        partialView = TextView(this).apply {
            textSize = 18f
            setTextColor(0xFF172033.toInt())
            gravity = Gravity.CENTER_VERTICAL
            minLines = 2
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        micButton = Button(this).apply {
            text = getString(R.string.ime_mic)
            setOnClickListener { onMicPressed() }
        }
        permissionButton = Button(this).apply {
            text = getString(R.string.ime_open_app)
            visibility = View.GONE
            setOnClickListener {
                startActivity(
                    Intent(this@VoiceImeService, com.example.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            }
        }
        root.addView(statusView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        root.addView(partialView, LinearLayout.LayoutParams.MATCH_PARENT, dp(64))
        root.addView(micButton, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        root.addView(permissionButton, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(actionButton("⌫") { currentInputConnection?.deleteSurroundingText(1, 0) }, weightedParams())
        actions.addView(actionButton(getString(R.string.ime_space)) { currentInputConnection?.commitText(" ", 1) }, weightedParams())
        actions.addView(actionButton(getString(R.string.ime_enter)) {
            currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }, weightedParams())
        actions.addView(actionButton("↩") { switchBackToPreviousKeyboard() }, weightedParams())
        root.addView(actions, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        panelActive = true
        ImeVisibility.setVisible(this, true)
        observeDictation()
        startListening()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        panelActive = false
        allowCommit = false
        ImeVisibility.setVisible(this, false)
        discardImeSession()
        super.onFinishInputView(finishingInput)
    }

    override fun onWindowHidden() {
        panelActive = false
        allowCommit = false
        ImeVisibility.setVisible(this, false)
        discardImeSession()
        super.onWindowHidden()
    }

    override fun onDestroy() {
        panelActive = false
        allowCommit = false
        ImeVisibility.setVisible(this, false)
        stateJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeDictation() {
        if (stateJob?.isActive == true) return
        stateJob = serviceScope.launch {
            dictation.state.collect { snapshot -> renderSnapshot(snapshot) }
        }
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            imeSessionRequested = false
            permissionButton.visibility = View.VISIBLE
            micButton.visibility = View.GONE
            statusView.text = getString(R.string.ime_need_mic_permission)
            return
        }
        val current = dictation.state.value
        if ((current.status is DictationStatus.Listening || current.status is DictationStatus.Processing) &&
            current.activeSource != "ime"
        ) return
        permissionButton.visibility = View.GONE
        micButton.visibility = View.VISIBLE
        imeSessionRequested = true
        allowCommit = true
        statusView.text = getString(R.string.ime_status_listening)
        dictation.start(source = "ime", onFinalResult = { text ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                if (panelActive && allowCommit && text.isNotBlank()) {
                    val previousCharacter = currentInputConnection?.getTextBeforeCursor(1, 0)?.lastOrNull()
                    val prefix = if (previousCharacter != null && !previousCharacter.isWhitespace()) " " else ""
                    currentInputConnection?.commitText(prefix + text, 1)
                    allowCommit = false
                    imeSessionRequested = false
                    panelActive = false
                    switchBackToPreviousKeyboard()
                }
            }
        })
    }

    private fun onMicPressed() {
        val snapshot = dictation.state.value
        if (snapshot.status is DictationStatus.Listening && snapshot.activeSource == "ime") {
            dictation.stopAndFinalize()
        } else {
            startListening()
        }
    }

    private fun renderSnapshot(snapshot: DictationSnapshot) {
        if (!::partialView.isInitialized) return
        partialView.text = snapshot.partialText
        statusView.text = when (snapshot.status) {
            is DictationStatus.Listening -> getString(R.string.ime_status_listening)
            is DictationStatus.Processing -> getString(R.string.ime_status_processing)
            is DictationStatus.NoSpeech -> getString(R.string.ime_status_no_speech)
            is DictationStatus.MissingMicPermission -> getString(R.string.ime_need_mic_permission)
            else -> getString(R.string.ime_status_ready)
        }
        if (snapshot.status is DictationStatus.MissingMicPermission) {
            permissionButton.visibility = View.VISIBLE
            micButton.visibility = View.GONE
        }
    }

    private fun discardImeSession() {
        if (imeSessionRequested) {
            imeSessionRequested = false
            dictation.stopAndDiscard("ime")
        }
    }

    private fun switchBackToPreviousKeyboard() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (runCatching { switchToPreviousInputMethod() }.getOrDefault(false)) return
        }
        (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.showInputMethodPicker()
    }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 12f
            minWidth = 0
            setOnClickListener { action() }
        }

    private fun weightedParams() = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
        setMargins(dp(2), 0, dp(2), 0)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
