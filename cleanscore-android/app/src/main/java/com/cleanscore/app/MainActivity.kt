package com.cleanscore.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cleanscore.app.ui.CleanScoreRoot
import com.cleanscore.app.ui.theme.CleanScoreTheme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CleanScoreApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            val isPro by container.proManager.isPro.collectAsStateWithLifecycle()
            val windowSize = calculateWindowSizeClass(this)
            CleanScoreTheme(settings = settings, isPro = isPro) {
                CleanScoreRoot(container = container, windowSizeClass = windowSize)
            }
        }
    }
}
