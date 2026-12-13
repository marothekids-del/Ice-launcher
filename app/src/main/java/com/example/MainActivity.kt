package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.core.firebase.configureAppCheck
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.IceLauncherTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            IceLauncherTheme {
                AppNavigation()
            }
        }
    }
}
