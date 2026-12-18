package com.upo.apptracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.upo.apptracker.ui.HomeScreen
import com.upo.apptracker.ui.theme.upoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            upoTheme {
                HomeScreen()
            }
        }
    }
}
