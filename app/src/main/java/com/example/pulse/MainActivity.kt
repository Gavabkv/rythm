package com.example.pulse

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.pulse.settings.AppLanguage
import com.example.pulse.ui.PulseApp
import com.example.pulse.ui.theme.PulseTheme
import org.osmdroid.config.Configuration as OsmConfig
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("pulse_settings", MODE_PRIVATE)
        val code = prefs.getString("app_language", AppLanguage.SYSTEM)
        val resolved = AppLanguage.resolve(code, Locale.getDefault().language)
        val config = Configuration(newBase.resources.configuration).apply {
            setLocale(AppLanguage.localeFor(resolved))
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        OsmConfig.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid/tiles")
        }
        setContent {
            PulseTheme {
                PulseApp()
            }
        }
    }
}