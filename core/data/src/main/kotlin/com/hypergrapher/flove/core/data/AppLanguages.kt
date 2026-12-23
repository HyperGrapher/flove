package com.hypergrapher.flove.core.data

import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** The language setting (M17). [tag] is null for "like the phone". */
enum class AppLanguage(
    val tag: String?,
) {
    System(null),
    English("en"),
    German("de"),
    ;

    companion object {
        fun of(tag: String?): AppLanguage = entries.firstOrNull { it.tag != null && it.tag == tag } ?: System

        /** The first of the phone's languages that Flove speaks, else English: what Android shows as well. */
        fun spoken(languages: List<String>): String =
            languages.firstOrNull { spoken -> entries.any { it.tag == spoken } } ?: "en"
    }
}

/** Reads and changes the app's language. A seam: changing it needs a running activity. */
interface AppLanguages {
    val chosen: AppLanguage

    /** What the app speaks now, "en" or "de". */
    val spoken: String

    /** Applies at once: the activity is created again. Call on the main thread. */
    fun choose(language: AppLanguage)
}

@Singleton
class AppCompatLanguages
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : AppLanguages {
        /**
         * Below Android 13 AppCompat writes the choice to a file a moment later. Until the process ends this is the
         * newer truth; from Android 13 the system has it (and may change it itself).
         */
        @Volatile
        private var justChosen: AppLanguage? = null

        override val chosen: AppLanguage
            get() =
                justChosen
                    ?: AppLanguage.of(LocaleManagerCompat.getApplicationLocales(context).languages().firstOrNull())

        override val spoken: String
            get() = chosen.tag ?: AppLanguage.spoken(LocaleManagerCompat.getSystemLocales(context).languages())

        override fun choose(language: AppLanguage) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) justChosen = language
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag.orEmpty()))
        }

        private fun LocaleListCompat.languages(): List<String> =
            (0 until size()).mapNotNull { get(it) }.map(Locale::getLanguage)
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class AppLanguagesModule {
    @Binds
    abstract fun languages(impl: AppCompatLanguages): AppLanguages
}
