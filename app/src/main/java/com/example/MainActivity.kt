package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.core.firebase.configureAppCheck
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.IceLauncherTheme
import com.example.ui.theme.IceThemeState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IceThemeState.init(this)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            IceLauncherTheme {
                AppNavigation()
            }
        }
    }
}
