package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SadoApplication
import com.example.data.db.TranscriptionEntity
import com.example.data.models.LanguageModelInfo
import com.example.data.models.ModelInstallState
import com.example.data.models.TinyAsrCatalog
import com.example.data.prefs.BubbleSize
import com.example.data.prefs.ScriptConversionMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UiLanguage
import com.example.data.prefs.UserSettings
import com.example.engine.DictationSnapshot
import com.example.engine.EngineSelfTestReport
import com.example.util.CrashReporter
import com.example.util.PermissionHelper
import com.example.util.PermissionSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class SadoViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as SadoApplication).container
    private val preferences = container.preferencesManager
    private val modelManager = container.modelManager
    private val historyRepo = container.historyRepository
    private val dictation = container.dictationSessionManager

    val settings: StateFlow<UserSettings> = preferences.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UserSettings(),
    )

    val modelStates: StateFlow<Map<String, ModelInstallState>> = modelManager.states
    val allModels: List<LanguageModelInfo> = TinyAsrCatalog.allModels
    val dictationState: StateFlow<DictationSnapshot> = dictation.state
    val engineAvailable: StateFlow<Boolean> = dictation.engineAvailable
    val isNativeEngineAvailable: Boolean
        get() = dictation.isNativeAvailable

    private val _permissions = MutableStateFlow(PermissionHelper.checkAll(application))
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    val historyItems: StateFlow<List<TranscriptionEntity>> = _historyQuery
        .flatMapLatest { query -> historyRepo.search(query) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    private val _showOnboardingOverride = MutableStateFlow(false)
    val showOnboardingOverride: StateFlow<Boolean> = _showOnboardingOverride.asStateFlow()

    private val _showCrashScreen = MutableStateFlow(CrashReporter.hasLog(application))
    val showCrashScreen: StateFlow<Boolean> = _showCrashScreen.asStateFlow()

    private val _selfTestReport = MutableStateFlow<EngineSelfTestReport?>(null)
    val selfTestReport: StateFlow<EngineSelfTestReport?> = _selfTestReport.asStateFlow()

    private val _isSelfTestRunning = MutableStateFlow(false)
    val isSelfTestRunning: StateFlow<Boolean> = _isSelfTestRunning.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = preferences.settings.first()
            dictation.restoreDraft(saved.draftTranscript)
        }
    }

    fun refreshPermissions() {
        _permissions.value = PermissionHelper.checkAll(getApplication())
        modelManager.refreshFromDisk()
    }

    fun totalStorageUsedBytes(): Long = modelManager.store.totalUsedBytes()
    fun readyModelCount(): Int = modelManager.store.readyCount()
    fun isActiveModelReady(): Boolean = modelManager.store.isModelReady(settings.value.activeLanguageCode)

    fun activeModelInfo(): LanguageModelInfo =
        TinyAsrCatalog.findByCode(settings.value.activeLanguageCode) ?: TinyAsrCatalog.allModels.first()

    // --- Dictation actions ---
    fun toggleInAppDictation() {
        dictation.startOrStop(source = TranscriptionEntity.SOURCE_IN_APP)
    }

    fun clearTranscript() = dictation.clearTranscript()
    fun convertTranscriptScript(toCyrillic: Boolean) = dictation.convertTranscriptScript(toCyrillic)
    fun dismissTransientStatus() = dictation.dismissTransientStatus()

    // --- Model manager actions ---
    fun downloadModel(model: LanguageModelInfo) {
        viewModelScope.launch { modelManager.downloadModel(model) }
    }

    fun cancelDownload(code: String) = modelManager.cancelDownload(code)

    fun deleteModel(model: LanguageModelInfo) {
        viewModelScope.launch { modelManager.deleteModel(model) }
    }

    fun setActiveLanguage(code: String) {
        viewModelScope.launch { preferences.setActiveLanguage(code) }
    }

    // --- History actions ---
    fun updateHistoryQuery(query: String) {
        _historyQuery.value = query
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { historyRepo.deleteById(id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { historyRepo.clearAll() }
    }

    // --- Settings & onboarding actions ---
    fun setBubbleEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setBubbleEnabled(enabled) }
    fun setBubbleSize(size: BubbleSize) = viewModelScope.launch { preferences.setBubbleSize(size) }
    fun resetBubbleTutorial() = viewModelScope.launch { preferences.setBubbleTutorialShown(false) }
    fun setAutoPunctuation(enabled: Boolean) = viewModelScope.launch { preferences.setAutoPunctuation(enabled) }
    fun setAutoCapitalization(enabled: Boolean) = viewModelScope.launch { preferences.setAutoCapitalization(enabled) }
    fun setVoiceCommandsEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setVoiceCommandsEnabled(enabled) }
    fun setScriptConversionMode(mode: ScriptConversionMode) = viewModelScope.launch { preferences.setScriptConversionMode(mode) }
    fun setSilenceTimeoutSec(sec: Int) = viewModelScope.launch { preferences.setSilenceTimeoutSec(sec) }
    fun setHapticFeedback(enabled: Boolean) = viewModelScope.launch { preferences.setHapticFeedback(enabled) }
    fun setHistoryEnabled(enabled: Boolean) = viewModelScope.launch { preferences.setHistoryEnabled(enabled) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferences.setThemeMode(mode) }
    fun setUiLanguage(language: UiLanguage) = viewModelScope.launch { preferences.setUiLanguage(language) }

    fun openOnboarding() {
        _showOnboardingOverride.value = true
    }

    fun completeOnboarding() {
        _showOnboardingOverride.value = false
        viewModelScope.launch { preferences.setOnboardingCompleted(true) }
    }

    fun openCrashScreen() {
        _showCrashScreen.value = true
    }

    fun dismissCrashScreen() {
        // Intentionally does NOT delete crash_log.txt — only user tapping Clear removes it.
        _showCrashScreen.value = false
    }

    fun runEngineSelfTest() {
        if (_isSelfTestRunning.value) return
        _isSelfTestRunning.value = true
        viewModelScope.launch {
            try {
                _selfTestReport.value = container.tinyAsrEngine.runSelfTest(modelManager)
            } catch (t: Throwable) {
                CrashReporter.appendError(
                    context = getApplication(),
                    source = "SadoViewModel.runEngineSelfTest",
                    message = t.message ?: t.javaClass.simpleName,
                    throwable = t,
                )
                _selfTestReport.value = EngineSelfTestReport(
                    libraryLoaded = container.tinyAsrEngine.isNativeAvailable,
                    modelsLoaded = false,
                    languageCount = 0,
                    languages = emptyList(),
                    tinyAsrVersion = null,
                    errorMessage = t.message ?: t.javaClass.simpleName,
                )
            } finally {
                _isSelfTestRunning.value = false
            }
        }
    }
}
