package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.MainActivity
import com.example.R
import com.example.SadoApplication
import com.example.data.models.TinyAsrCatalog
import com.example.data.prefs.ThemeMode
import com.example.engine.DictationSnapshot
import com.example.engine.DictationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.min

/** Offline voice keyboard backed by the existing dictation session manager. */
class VoiceImeService : InputMethodService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container by lazy { (application as SadoApplication).container }
    private val dictation by lazy { container.dictationSessionManager }
    private val deleteHandler = Handler(Looper.getMainLooper())
    private val repeatDelete = object : Runnable {
        override fun run() {
            deleteBackward()
            deleteHandler.postDelayed(this, 65L)
        }
    }

    private lateinit var rootView: LinearLayout
    private lateinit var statusView: TextView
    private lateinit var partialView: TextView
    private lateinit var micButton: TextView
    private lateinit var micHelpButton: TextView
    private lateinit var languageView: TextView

    @Volatile private var panelActive = false
    @Volatile private var allowCommit = false
    @Volatile private var continueAfterFinalization = true
    private var imeSessionRequested = false
    private var hapticEnabled = true
    private var accentColor = 0xFF245CC5.toInt()
    private var listeningColor = 0xFFC43B45.toInt()
    private var stateJob: kotlinx.coroutines.Job? = null

    override fun onCreateInputView(): View {
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val panelBackgroundColor = if (dark) 0xFF111827.toInt() else 0xFFF4F6FA.toInt()
        val surface = if (dark) 0xFF1F2937.toInt() else 0xFFFFFFFF.toInt()
        val primaryTextColor = if (dark) 0xFFF3F4F6.toInt() else 0xFF172033.toInt()
        val secondary = if (dark) 0xFFB8C2D2.toInt() else 0xFF566176.toInt()
        val accent = if (dark) 0xFF8AB4F8.toInt() else 0xFF245CC5.toInt()
        accentColor = accent

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(panelBackgroundColor)
        }
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val navigation = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.setPadding(
                dp(12) + navigation.left,
                dp(8) + navigation.top,
                dp(12) + navigation.right,
                dp(8) + navigation.bottom,
            )
            insets
        }
        ViewCompat.requestApplyInsets(rootView)

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val keyboardButton = textButton("⌨  " + getString(R.string.ime_keyboard_label), surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_keyboard)
            setOnClickListener { tap(this); switchBackToPreviousKeyboard() }
        }
        languageView = TextView(this).apply {
            text = getString(R.string.ime_status_ready)
            textSize = 13f
            setTextColor(secondary)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val settingsButton = textButton("⚙", surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_settings)
            setOnClickListener { tap(this); openSettings() }
        }
        topRow.addView(keyboardButton, LinearLayout.LayoutParams(0, dp(48), 0.9f))
        topRow.addView(languageView, LinearLayout.LayoutParams(0, dp(48), 1.2f))
        topRow.addView(settingsButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        rootView.addView(topRow, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val center = LinearLayout(this).apply {
            orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        statusView = TextView(this).apply {
            text = getString(R.string.ime_status_ready)
            textSize = if (landscape) 12f else 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(secondary)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        partialView = TextView(this).apply {
            text = getString(R.string.ime_partial_placeholder)
            textSize = if (landscape) 14f else 16f
            setTextColor(primaryTextColor)
            gravity = Gravity.CENTER
            minLines = if (landscape || resources.configuration.screenWidthDp < 360) 1 else 2
            maxLines = if (landscape) 2 else 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        val micSize = when {
            landscape -> 68
            resources.configuration.screenWidthDp < 360 -> 76
            else -> 104
        }
        micButton = TextView(this).apply {
            text = "🎙"
            textSize = 34f
            gravity = Gravity.CENTER
            contentDescription = getString(R.string.ime_mic_start)
            background = circleDrawable(accent)
            setOnClickListener { tap(this); onMicPressed() }
            isFocusable = true
            minWidth = dp(48)
            minHeight = dp(48)
        }
        micHelpButton = textButton(getString(R.string.ime_open_app), surface, accent, 48).apply {
            visibility = View.GONE
            setOnClickListener { tap(this); openApp() }
        }
        if (landscape) {
            center.addView(micButton, LinearLayout.LayoutParams(dp(micSize), dp(micSize)).apply {
                gravity = Gravity.CENTER_VERTICAL
                marginEnd = dp(8)
            })
            val infoColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                addView(statusView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                addView(partialView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                addView(micHelpButton, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            center.addView(infoColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        } else {
            center.addView(statusView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            center.addView(partialView, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            center.addView(micButton, LinearLayout.LayoutParams(dp(micSize), dp(micSize)).apply {
                gravity = Gravity.CENTER
                topMargin = dp(4)
                bottomMargin = dp(4)
            })
            center.addView(micHelpButton, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        rootView.addView(center, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams(0, 0, 1f))

        val commaKey = textButton(",", surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_comma)
            setOnClickListener { tap(this); commitText(",") }
        }
        val periodKey = textButton(".", surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_period)
            setOnClickListener { tap(this); commitText(".") }
        }
        val questionKey = textButton("?", surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_question)
            setOnClickListener { tap(this); commitText("?") }
        }
        val spaceKey = textButton(getString(R.string.ime_space), surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_space)
            textSize = 12f
            setOnClickListener { tap(this); commitText(" ") }
        }
        val backspace = textButton("⌫", surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_backspace)
            setOnClickListener { tap(this); deleteBackward() }
            setOnLongClickListener {
                tap(this)
                deleteBackward()
                deleteHandler.postDelayed(repeatDelete, 65L)
                true
            }
            setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP ||
                    event.action == android.view.MotionEvent.ACTION_CANCEL
                ) deleteHandler.removeCallbacks(repeatDelete)
                false
            }
        }
        val enterKey = textButton("↵", surface, primaryTextColor, 48).apply {
            contentDescription = getString(R.string.ime_action_enter)
            setOnClickListener { tap(this); performEditorAction() }
        }
        if (resources.configuration.screenWidthDp < 360) {
            // Keep every key at least 48dp wide on narrow portrait screens.
            val punctuationRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(commaKey, actionParams(1f))
                addView(periodKey, actionParams(1f))
                addView(questionKey, actionParams(1f))
            }
            val utilityRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(spaceKey, actionParams(2f))
                addView(backspace, actionParams(1f))
                addView(enterKey, actionParams(1f))
            }
            val actionRows = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(punctuationRow, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                addView(utilityRow, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            rootView.addView(actionRows, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        } else {
            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(commaKey, actionParams(1f))
                addView(periodKey, actionParams(1f))
                addView(questionKey, actionParams(1f))
                addView(spaceKey, actionParams(1.8f))
                addView(backspace, actionParams(1f))
                addView(enterKey, actionParams(1f))
            }
            rootView.addView(actions, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        refreshLanguageAndTheme()
        return rootView
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        panelActive = true
        allowCommit = true
        continueAfterFinalization = true
        ImeVisibility.setVisible(this, true)
        observeDictation()
        refreshLanguageAndTheme()
        startListening()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        closePanel()
        super.onFinishInputView(finishingInput)
    }

    override fun onWindowHidden() {
        closePanel()
        super.onWindowHidden()
    }

    override fun onDestroy() {
        closePanel()
        deleteHandler.removeCallbacks(repeatDelete)
        stateJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun closePanel() {
        panelActive = false
        allowCommit = false
        continueAfterFinalization = false
        ImeVisibility.setVisible(this, false)
        deleteHandler.removeCallbacks(repeatDelete)
        discardImeSession()
    }

    private fun observeDictation() {
        if (stateJob?.isActive == true) return
        stateJob = serviceScope.launch {
            dictation.state.collect { snapshot -> renderSnapshot(snapshot) }
        }
    }

    private fun refreshLanguageAndTheme() {
        serviceScope.launch {
            val settings = container.preferencesManager.settings.first()
            hapticEnabled = settings.hapticFeedback
            val language = TinyAsrCatalog.findByCode(settings.activeLanguageCode)
            languageView.text = language?.nativeName ?: settings.activeLanguageCode
            applyTheme(settings.themeMode)
        }
    }

    private fun applyTheme(mode: ThemeMode) {
        if (!::rootView.isInitialized) return
        val dark = when (mode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
        val background = if (dark) 0xFF111827.toInt() else 0xFFF4F6FA.toInt()
        val surface = if (dark) 0xFF1F2937.toInt() else 0xFFFFFFFF.toInt()
        val foreground = if (dark) 0xFFF3F4F6.toInt() else 0xFF172033.toInt()
        val secondary = if (dark) 0xFFB8C2D2.toInt() else 0xFF566176.toInt()
        accentColor = if (dark) 0xFF8AB4F8.toInt() else 0xFF245CC5.toInt()
        rootView.setBackgroundColor(background)
        statusView.setTextColor(secondary)
        partialView.setTextColor(foreground)
        languageView.setTextColor(secondary)
        styleActionViews(rootView, surface, foreground, accentColor)
        val listening = dictation.state.value.status is DictationStatus.Listening &&
            dictation.state.value.activeSource == "ime"
        micButton.background = circleDrawable(if (listening) listeningColor else accentColor)
    }

    private fun styleActionViews(view: View, surface: Int, foreground: Int, accent: Int) {
        if (view is TextView && view.isClickable && view !== micButton) {
            view.background = roundedDrawable(surface, 14)
            view.setTextColor(if (view === micHelpButton) accent else foreground)
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                styleActionViews(view.getChildAt(index), surface, foreground, accent)
            }
        }
    }

    private fun startListening() {
        if (!panelActive) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            imeSessionRequested = false
            allowCommit = false
            showOpenAppMessage(getString(R.string.ime_need_mic_permission))
            return
        }
        val current = dictation.state.value
        if ((current.status is DictationStatus.Listening || current.status is DictationStatus.Processing) &&
            current.activeSource != "ime"
        ) {
            statusView.text = getString(R.string.ime_status_processing)
            return
        }
        micHelpButton.visibility = View.GONE
        micButton.visibility = View.VISIBLE
        imeSessionRequested = true
        allowCommit = true
        continueAfterFinalization = true
        dictation.start(source = "ime", onFinalResult = { recognizedText ->
            serviceScope.launch(Dispatchers.Main.immediate) {
                if (!panelActive || !allowCommit || recognizedText.isBlank()) return@launch
                val previousCharacter = currentInputConnection?.getTextBeforeCursor(1, 0)?.lastOrNull()
                val prefix = if (previousCharacter != null && !previousCharacter.isWhitespace()) " " else ""
                currentInputConnection?.commitText(prefix + recognizedText, 1)
                if (continueAfterFinalization) {
                    // start() waits for the previous record job to finish before reopening AudioRecord.
                    startListening()
                } else {
                    imeSessionRequested = false
                    allowCommit = false
                }
            }
        })
    }

    private fun onMicPressed() {
        val snapshot = dictation.state.value
        if (snapshot.status is DictationStatus.Listening && snapshot.activeSource == "ime") {
            // A manual stop finalizes this phrase but deliberately does not auto-restart.
            continueAfterFinalization = false
            statusView.text = getString(R.string.ime_status_processing)
            dictation.stopAndFinalize()
        } else if (snapshot.status !is DictationStatus.Processing) {
            startListening()
        }
    }

    private fun renderSnapshot(snapshot: DictationSnapshot) {
        if (!::partialView.isInitialized) return
        if (snapshot.partialText.isNotBlank()) {
            partialView.text = snapshot.partialText
        } else if (snapshot.status !is DictationStatus.Processing) {
            partialView.text = getString(R.string.ime_partial_placeholder)
        }
        val listening = snapshot.status is DictationStatus.Listening && snapshot.activeSource == "ime"
        val processing = snapshot.status is DictationStatus.Processing && snapshot.activeSource == "ime"
        statusView.text = when {
            listening -> getString(R.string.ime_status_listening)
            processing -> getString(R.string.ime_status_processing)
            snapshot.status is DictationStatus.NoSpeech && snapshot.activeSource == "ime" ->
                getString(R.string.ime_status_no_speech)
            snapshot.status is DictationStatus.MissingMicPermission ->
                getString(R.string.ime_need_mic_permission)
            snapshot.status is DictationStatus.MissingModel ->
                getString(R.string.ime_status_missing_model)
            snapshot.status is DictationStatus.NativeEngineMissing ->
                getString(R.string.ime_status_native_missing)
            snapshot.status is DictationStatus.Error ->
                getString(R.string.ime_status_error)
            else -> getString(R.string.ime_status_ready)
        }
        if (listening) {
            micButton.text = "■"
            micButton.contentDescription = getString(R.string.ime_mic_stop)
            val pulse = min(snapshot.amplitude.coerceIn(0f, 1f) * 0.16f, 0.16f)
            micButton.scaleX = 1f + pulse
            micButton.scaleY = 1f + pulse
            micButton.background = circleDrawable(listeningColor)
        } else {
            micButton.text = if (processing) "…" else "🎙"
            micButton.contentDescription = getString(R.string.ime_mic_start)
            micButton.scaleX = 1f
            micButton.scaleY = 1f
            micButton.background = circleDrawable(if (processing) 0xFF8B95A7.toInt() else accentColor)
        }

        when (snapshot.status) {
            is DictationStatus.MissingMicPermission,
            is DictationStatus.MissingModel,
            is DictationStatus.NativeEngineMissing,
            is DictationStatus.Error -> {
                imeSessionRequested = false
                allowCommit = false
                micButton.visibility = View.GONE
                micHelpButton.visibility = View.VISIBLE
            }
            is DictationStatus.NoSpeech -> {
                if (snapshot.activeSource == "ime") {
                    imeSessionRequested = false
                    allowCommit = false
                    continueAfterFinalization = false
                }
                micHelpButton.visibility = View.GONE
                micButton.visibility = View.VISIBLE
            }
            else -> {
                micHelpButton.visibility = View.GONE
                micButton.visibility = View.VISIBLE
            }
        }
    }

    private fun showOpenAppMessage(message: String) {
        statusView.text = message
        micButton.visibility = View.GONE
        micHelpButton.visibility = View.VISIBLE
    }

    private fun discardImeSession() {
        if (imeSessionRequested) {
            imeSessionRequested = false
            dictation.stopAndDiscard("ime")
        } else {
            // Also cancels a queued restart if the prior phrase has already finalized.
            dictation.stopAndDiscard("ime")
        }
    }

    private fun performEditorAction() {
        val connection = currentInputConnection ?: return
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION)
            ?: EditorInfo.IME_ACTION_UNSPECIFIED
        if (action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            connection.performEditorAction(action)
        } else {
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun commitText(value: String) {
        currentInputConnection?.commitText(value, 1)
    }

    private fun deleteBackward() {
        val connection = currentInputConnection ?: return
        val selected = connection.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            connection.commitText("", 1)
        } else {
            connection.deleteSurroundingText(1, 0)
        }
    }

    private fun openSettings() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra("open_settings", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    private fun openApp() {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    private fun switchBackToPreviousKeyboard() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            if (runCatching { switchToPreviousInputMethod() }.getOrDefault(false)) return
        }
        (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.showInputMethodPicker()
    }

    private fun textButton(label: String, surface: Int, foreground: Int, height: Int): TextView =
        TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(foreground)
            gravity = Gravity.CENTER
            minWidth = dp(48)
            minHeight = dp(height)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = roundedDrawable(surface, 14)
            isFocusable = true
        }

    private fun actionParams(weight: Float) = LinearLayout.LayoutParams(0, dp(48), weight).apply {
        setMargins(dp(2), dp(2), dp(2), dp(2))
    }

    private fun roundedDrawable(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun circleDrawable(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun tap(view: View) {
        if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
