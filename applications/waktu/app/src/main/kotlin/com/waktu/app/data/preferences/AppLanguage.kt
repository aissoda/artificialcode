package com.waktu.app.data.preferences

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.waktu.app.R

/**
 * Per-app language. AppCompat owns the persisted locale (autoStoreLocales in the manifest),
 * so Android resources - including stringResource calls in peer screens - follow the choice.
 * English is the explicit first-launch default, even on a Malay system.
 */
enum class AppLanguage(
    val tag: String,
    @StringRes val labelRes: Int,
) {
    ENGLISH("en", R.string.language_english),
    MALAY("ms", R.string.language_malay),
    ;

    companion object {
        val default: AppLanguage = ENGLISH

        fun fromTag(raw: String?): AppLanguage =
            entries.firstOrNull { it.tag == raw?.substringBefore('-') } ?: default

        fun current(): AppLanguage {
            val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            return fromTag(tags.split(',').firstOrNull())
        }

        fun apply(language: AppLanguage) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(language.tag),
            )
        }

        /** Must be called after Activity.onCreate so the framework LocaleManager is attached. */
        fun ensureDefault() {
            if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                apply(default)
            }
        }
    }
}
