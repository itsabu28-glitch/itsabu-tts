package com.example

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.example.data.models.ModelInstallState
import com.example.data.prefs.ThemeMode
import com.example.ui.SadoViewModel
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.CrashLogScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LanguagesScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.CrashReporter
import com.example.util.LocaleHelper

enum class SadoTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Mic, Icons.Outlined.Mic, "nav_home"),
    LANGUAGES("languages", R.string.nav_languages, Icons.Rounded.Translate, Icons.Outlined.Translate, "nav_languages"),
    HISTORY("history", R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
    SETTINGS("settings", R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
    ABOUT("about", R.string.nav_about, Icons.Rounded.Info, Icons.Outlined.Info, "nav_about"),
}

class MainActivity : ComponentActivity() {

    private val appViewModel: SadoViewModel by viewModels()

    @Volatile
    private var startDictationAfterMicGrant = false

    // Hoisted Activity Result launchers registered before the Activity is STARTED.
    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        appViewModel.refreshPermissions()
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        if (startDictationAfterMicGrant && micGranted) {
            startDictationAfterMicGrant = false
            appViewModel.toggleInAppDictation()
        } else {
            startDictationAfterMicGrant = false
        }
    }

    private val settingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        appViewModel.refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ItsabuTtsRoot(
                activity = this,
                viewModel = appViewModel,
                onRequestMicPermission = { triggerDictationAfterGrant ->
                    requestPermissionsSafely(
                        permissions = arrayOf(Manifest.permission.RECORD_AUDIO),
                        startDictationAfterGrant = triggerDictationAfterGrant,
                    )
                },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        requestPermissionsSafely(
                            permissions = arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            startDictationAfterGrant = false,
                        )
                    } else {
                        appViewModel.refreshPermissions()
                    }
                },
                onOpenOverlaySettings = { openOverlaySettingsSafely() },
                onOpenAccessibilitySettings = { openAccessibilitySettingsSafely() },
                onOpenAppInfoSettings = { openAppInfoSettingsSafely() },
                onOpenImeSettings = { openImeSettingsSafely() },
            )
        }
    }

    private fun requestPermissionsSafely(
        permissions: Array<String>,
        startDictationAfterGrant: Boolean,
    ) {
        startDictationAfterMicGrant = startDictationAfterGrant
        try {
            permissionsLauncher.launch(permissions)
        } catch (t: Throwable) {
            startDictationAfterMicGrant = false
            CrashReporter.appendError(
                context = this,
                source = "MainActivity.permissionsLauncher",
                message = "Failed to launch runtime permission request: ${permissions.joinToString()}",
                throwable = t,
            )
            appViewModel.openCrashScreen()
        }
    }

    private fun openOverlaySettingsSafely(): Boolean {
        return launchSettingsIntent(
            intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"),
            ),
            source = "MainActivity.openOverlaySettings",
            fallbackToAppInfo = true,
        )
    }

    private fun openAccessibilitySettingsSafely(): Boolean {
        return launchSettingsIntent(
            intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            source = "MainActivity.openAccessibilitySettings",
            fallbackToAppInfo = false,
        )
    }

    private fun openImeSettingsSafely(): Boolean =
        launchSettingsIntent(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS), "MainActivity.openImeSettings", false)

    private fun openAppInfoSettingsSafely(): Boolean {
        return launchSettingsIntent(
            intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"),
            ),
            source = "MainActivity.openAppInfoSettings",
            fallbackToAppInfo = false,
        )
    }

    private fun launchSettingsIntent(
        intent: Intent,
        source: String,
        fallbackToAppInfo: Boolean,
    ): Boolean {
        return try {
            settingsLauncher.launch(intent)
            true
        } catch (anf: ActivityNotFoundException) {
            CrashReporter.appendError(this, source, "Settings activity not found", anf)
            if (fallbackToAppInfo) openAppInfoSettingsSafely()
            false
        } catch (se: SecurityException) {
            CrashReporter.appendError(this, source, "Settings launch blocked (SecurityException)", se)
            if (fallbackToAppInfo) openAppInfoSettingsSafely()
            false
        } catch (t: Throwable) {
            CrashReporter.appendError(this, source, "Settings launch failed", t)
            if (fallbackToAppInfo) openAppInfoSettingsSafely()
            false
        }
    }
}

private fun Context.findComponentActivity(): ComponentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is ComponentActivity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun ItsabuTtsRoot(
    activity: ComponentActivity,
    viewModel: SadoViewModel,
    onRequestMicPermission: (triggerDictationAfterGrant: Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenOverlaySettings: () -> Boolean,
    onOpenAccessibilitySettings: () -> Boolean,
    onOpenAppInfoSettings: () -> Boolean,
    onOpenImeSettings: () -> Boolean,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val modelStates by viewModel.modelStates.collectAsStateWithLifecycle()
    val dictationState by viewModel.dictationState.collectAsStateWithLifecycle()
    val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historyQuery.collectAsStateWithLifecycle()
    val showOnboardingOverride by viewModel.showOnboardingOverride.collectAsStateWithLifecycle()
    val showCrashScreen by viewModel.showCrashScreen.collectAsStateWithLifecycle()
    val selfTestReport by viewModel.selfTestReport.collectAsStateWithLifecycle()
    val isSelfTestRunning by viewModel.isSelfTestRunning.collectAsStateWithLifecycle()
    val engineAvailable by viewModel.engineAvailable.collectAsStateWithLifecycle()

    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, settings.uiLanguage) {
        LocaleHelper.wrapContext(baseContext, settings.uiLanguage)
    }

    // Startup self-check: ensure our Compose tree has a valid ComponentActivity host.
    val isValidComponentActivityHost = remember(localizedContext, activity) {
        val found = localizedContext.findComponentActivity()
        if (found == null) {
            CrashReporter.appendError(
                context = baseContext,
                source = "ItsabuTtsRoot.selfCheck",
                message = "Host context is not a ComponentActivity (${baseContext.javaClass.name})",
            )
            false
        } else {
            true
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val darkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // Explicitly preserve all Activity-scoped Compose owners alongside the localized Context.
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalActivityResultRegistryOwner provides activity,
        LocalOnBackPressedDispatcherOwner provides activity,
        LocalViewModelStoreOwner provides activity,
        LocalLifecycleOwner provides activity,
    ) {
        MyApplicationTheme(darkTheme = darkTheme) {
            val shouldShowOnboarding = !settings.onboardingCompleted || showOnboardingOverride
            if (!isValidComponentActivityHost || showCrashScreen) {
                CrashLogScreen(
                    selfTestReport = selfTestReport,
                    isSelfTestRunning = isSelfTestRunning,
                    onRunSelfTest = viewModel::runEngineSelfTest,
                    onContinue = viewModel::dismissCrashScreen,
                )
            } else if (shouldShowOnboarding) {
                OnboardingScreen(
                    permissions = permissions,
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onRequestMicPermission = { onRequestMicPermission(false) },
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onOpenOverlaySettings = { onOpenOverlaySettings() },
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenAppInfoSettings = { onOpenAppInfoSettings() },
                    onOpenImeSettings = onOpenImeSettings,
                    onFinish = viewModel::completeOnboarding,
                )
            } else {
                var currentTab by rememberSaveable {
                    mutableStateOf(
                        if (activity.intent.getBooleanExtra("open_settings", false)) SadoTab.SETTINGS
                        else SadoTab.HOME,
                    )
                }
                val activeModel = remember(settings.activeLanguageCode) { viewModel.activeModelInfo() }
                val activeReady = modelStates[activeModel.code] is ModelInstallState.Ready
                val totalUsedBytes = remember(modelStates) { viewModel.totalStorageUsedBytes() }
                val readyCount = remember(modelStates) { viewModel.readyModelCount() }
                val snackbarHostState = remember { SnackbarHostState() }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar {
                                    SadoTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        val label = stringResource(tab.labelRes)
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = label,
                                                )
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag(tab.testTag),
                                        )
                                    }
                                }
                            }
                        },
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            if (useRail) {
                                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                                    SadoTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        val label = stringResource(tab.labelRes)
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { currentTab = tab },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = label,
                                                )
                                            },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag(tab.testTag),
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                when (currentTab) {
                                    SadoTab.HOME -> HomeScreen(
                                        activeModel = activeModel,
                                        isActiveModelReady = activeReady,
                                        permissions = permissions,
                                        dictationState = dictationState,
                                        onToggleMic = {
                                            if (!permissions.recordAudio) {
                                                onRequestMicPermission(true)
                                            } else {
                                                viewModel.toggleInAppDictation()
                                            }
                                        },
                                        onClear = viewModel::clearTranscript,
                                        onConvertScript = viewModel::convertTranscriptScript,
                                        onOpenLanguages = { currentTab = SadoTab.LANGUAGES },
                                        onOpenOnboarding = viewModel::openOnboarding,
                                        onOpenErrors = viewModel::openCrashScreen,
                                    )
                                    SadoTab.LANGUAGES -> LanguagesScreen(
                                        allModels = viewModel.allModels,
                                        modelStates = modelStates,
                                        activeLanguageCode = settings.activeLanguageCode,
                                        totalUsedBytes = totalUsedBytes,
                                        readyCount = readyCount,
                                        onDownload = viewModel::downloadModel,
                                        onCancelDownload = viewModel::cancelDownload,
                                        onDelete = viewModel::deleteModel,
                                        onSetActive = viewModel::setActiveLanguage,
                                    )
                                    SadoTab.HISTORY -> HistoryScreen(
                                        items = historyItems,
                                        searchQuery = historyQuery,
                                        historyEnabled = settings.historyEnabled,
                                        onSearchQueryChange = viewModel::updateHistoryQuery,
                                        onToggleHistoryEnabled = viewModel::setHistoryEnabled,
                                        onDeleteItem = viewModel::deleteHistoryItem,
                                        onClearAll = viewModel::clearAllHistory,
                                    )
                                    SadoTab.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        isNativeEngineAvailable = engineAvailable,
                                        onBubbleEnabledChange = viewModel::setBubbleEnabled,
                                        onBubbleSizeChange = viewModel::setBubbleSize,
                                        onResetTutorial = viewModel::resetBubbleTutorial,
                                        onAutoPunctuationChange = viewModel::setAutoPunctuation,
                                        onAutoCapitalizationChange = viewModel::setAutoCapitalization,
                                        onVoiceCommandsChange = viewModel::setVoiceCommandsEnabled,
                                        onScriptModeChange = viewModel::setScriptConversionMode,
                                        onSilenceTimeoutChange = viewModel::setSilenceTimeoutSec,
                                        onHapticChange = viewModel::setHapticFeedback,
                                        onHistoryEnabledChange = viewModel::setHistoryEnabled,
                                        onThemeModeChange = viewModel::setThemeMode,
                                        onUiLanguageChange = viewModel::setUiLanguage,
                                        onOpenOnboarding = viewModel::openOnboarding,
                                        onOpenErrors = viewModel::openCrashScreen,
                                        onOpenImeSettings = onOpenImeSettings,
                                    )
                                    SadoTab.ABOUT -> AboutScreen(
                                        snackbarHostState = snackbarHostState,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
