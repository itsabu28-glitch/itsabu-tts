package com.example.util

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import com.example.data.prefs.UiLanguage
import java.util.Locale

/**
 * Applies the selected [UiLanguage] while preserving the original [base] ContextWrapper chain.
 *
 * Returning a [ContextWrapper] that wraps [base] (instead of returning raw
 * `createConfigurationContext(config)`) ensures Compose owner lookups such as
 * `LocalActivityResultRegistryOwner`, `LocalOnBackPressedDispatcherOwner`, and
 * `findActivity()` never lose the hosting `ComponentActivity`.
 */
object LocaleHelper {
    fun wrapContext(base: Context, language: UiLanguage): Context {
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        val localizedConfigContext = base.createConfigurationContext(config)
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = localizedConfigContext.resources
            override fun getAssets(): AssetManager = localizedConfigContext.assets
        }
    }
}
