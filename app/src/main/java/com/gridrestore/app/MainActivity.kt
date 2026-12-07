package com.gridrestore.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.gridrestore.app.ui.AppViewModel
import com.gridrestore.app.ui.screens.HomeScreen
import com.gridrestore.app.ui.theme.GridRestoreTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GridRestoreTheme {
                HomeScreen(vm)
            }
        }
    }
}
