package com.ownpace.app.ui

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** The language of the app: the phone's, or one picked in settings. */
enum class AppLanguage(val tag: String?) { AUTO(null), SPANISH("es-ES"), ENGLISH("en-US") }

object LanguageStore {
    var chosen by mutableStateOf(AppLanguage.AUTO)
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

    fun choose(context: Context, language: AppLanguage) {
        chosen = language
        prefs(context).edit().putString("language", language.name).apply()
    }

    /** [context] reading its texts in the chosen language, which also becomes the one dates and numbers use. */
    fun localized(context: Context): Context {
        chosen = AppLanguage.entries.firstOrNull { it.name == prefs(context).getString("language", null) } ?: AppLanguage.AUTO
        val locale = chosen.tag?.let(Locale::forLanguageTag)
        Locale.setDefault(locale ?: Resources.getSystem().configuration.locales[0])
        if (locale == null) return context
        val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return context.createConfigurationContext(configuration)
    }
}
