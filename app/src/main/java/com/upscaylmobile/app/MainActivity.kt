package com.upscaylmobile.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.upscaylmobile.app.ui.UpscalerScreen
import com.upscaylmobile.app.ui.UpscalerViewModel
import com.upscaylmobile.app.ui.theme.UpscaylMobileTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UpscaylMobileTheme {
                val viewModel: UpscalerViewModel = viewModel()
                UpscalerScreen(viewModel = viewModel)
            }
        }
    }
}
