package com.example

import android.app.Application
import com.example.data.db.HistoryRepository
import com.example.data.db.SadoDatabase
import com.example.data.models.ModelManager
import com.example.data.prefs.PreferencesManager
import com.example.engine.DictationSessionManager
import com.example.engine.TinyAsrEngine
import com.example.text.VoiceCommandParser
import com.example.util.CrashReporter

class AppContainer(application: Application) {
    val database: SadoDatabase by lazy { SadoDatabase.getInstance(application) }
    val historyRepository: HistoryRepository by lazy { HistoryRepository(database.transcriptionDao()) }
    val preferencesManager: PreferencesManager by lazy { PreferencesManager(application) }
    val modelManager: ModelManager by lazy { ModelManager(application) }
    val tinyAsrEngine: TinyAsrEngine by lazy { TinyAsrEngine(application) }
    val voiceCommandParser: VoiceCommandParser by lazy { VoiceCommandParser.fromRawResource(application) }
    val dictationSessionManager: DictationSessionManager by lazy {
        DictationSessionManager(
            context = application,
            engine = tinyAsrEngine,
            modelManager = modelManager,
            preferences = preferencesManager,
            historyRepository = historyRepository,
            voiceCommandParser = voiceCommandParser,
        )
    }
}

class SadoApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        // Install global crash handler first before any initialization can throw.
        CrashReporter.install(this)
        super.onCreate()
        // Never load native libraries or ASR models during Application startup.
    }
}
