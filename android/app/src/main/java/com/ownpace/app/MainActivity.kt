package com.ownpace.app

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import com.ownpace.app.ui.App
import com.ownpace.app.ui.AppTheme
import com.ownpace.app.ui.Appearance
import com.ownpace.app.ui.AppearanceStore
import com.ownpace.app.ui.DarkPalette
import com.ownpace.app.ui.LanguageStore
import com.ownpace.app.ui.LightPalette
import com.ownpace.app.ui.Line

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(LanguageStore.localized(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppearanceStore.load(this)
        enableEdgeToEdge()
        setContent {
            val dark = when (AppearanceStore.chosen) {
                Appearance.AUTO -> isSystemInDarkTheme()
                Appearance.LIGHT -> false
                Appearance.DARK -> true
            }
            Line.palette = if (dark) DarkPalette else LightPalette
            // The status and navigation bar icons have to stand out on the chosen background.
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }
            AppTheme { App() }
        }
    }
}
