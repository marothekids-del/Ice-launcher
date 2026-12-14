package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.example.core.firebase.configureAppCheck
import com.example.core.service.IceWakeLockService
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.IceLauncherTheme
import com.example.ui.theme.IceThemeState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IceThemeState.init(this)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        if (IceThemeState.acquireWakeLock) {
            IceWakeLockService.start(this)
        }

        lifecycleScope.launch {
            IceWakeLockService.exitRequested.collect {
                finishAndRemoveTask()
            }
        }

        setContent {
            IceLauncherTheme {
                AppNavigation()
            }
        }
    }
}
