package com.soundbridge.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.soundbridge.music.ui.MainViewModel
import com.soundbridge.music.ui.SoundBridgeApp
import com.soundbridge.music.ui.theme.SoundBridgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as SoundBridgeApplication
        setContent {
            SoundBridgeTheme {
                val vm: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(
                        repository = app.repository,
                        playbackController = app.playbackController
                    )
                )
                SoundBridgeApp(viewModel = vm)
            }
        }
    }
}
