package com.example.cyberpunktcg

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.activity.ComponentActivity
import java.util.Locale

// Android 13+ keeps app languages in sync with system settings. Older devices
// use the same local selection for the main screen and the scanner.
abstract class CompanionActivity : ComponentActivity() {
    private val languages get() = getSharedPreferences("language", MODE_PRIVATE)

    override fun attachBaseContext(newBase: Context) {
        val tag = newBase.getSharedPreferences("language", MODE_PRIVATE).getString("tag", null)
        if (Build.VERSION.SDK_INT < 33 && !tag.isNullOrEmpty()) {
            val configuration = Configuration(newBase.resources.configuration)
            configuration.setLocales(LocaleList(Locale.forLanguageTag(tag)))
            super.attachBaseContext(newBase.createConfigurationContext(configuration))
        } else {
            super.attachBaseContext(newBase)
        }
    }

    fun currentLanguage(): String = if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags().substringBefore('-')
    } else languages.getString("tag", "").orEmpty()

    fun changeLanguage(tag: String) {
        if (tag == currentLanguage()) return
        if (Build.VERSION.SDK_INT >= 33) {
            getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        } else {
            languages.edit().putString("tag", tag).apply()
            recreate()
        }
    }
}
