package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FormatShiftScreen
import com.example.ui.FormatShiftViewModel
import com.example.ui.theme.FormatShiftTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: FormatShiftViewModel = viewModel()
            val isDark by viewModel.isDarkTheme.collectAsStateWithLifecycle()
            FormatShiftTheme(darkTheme = isDark) {
                FormatShiftScreen(viewModel = viewModel)
            }
        }
    }
}
