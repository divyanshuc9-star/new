package com.soundbridge.music

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.soundbridge.music.ui.MainViewModel
import com.soundbridge.music.ui.SoundBridgeApp
import com.soundbridge.music.ui.theme.SoundBridgeTheme

class MainActivity : ComponentActivity() {

    private lateinit var mainViewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as SoundBridgeApplication
        mainViewModel = ViewModelProvider(
            this,
            MainViewModel.Factory(
                repository = app.repository,
                playbackController = app.playbackController
            )
        )[MainViewModel::class.java]

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            SoundBridgeTheme {
                SoundBridgeApp(viewModel = mainViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                val sharedUri = extractSharedUri(intent)
                val fileName = sharedUri?.let(::resolveDisplayName)
                if (!sharedText.isNullOrBlank() || sharedUri != null) {
                    mainViewModel.handleIncomingShare(
                        textOrUrl = sharedText,
                        fileUri = sharedUri,
                        fileName = fileName
                    )
                    // Consume action so configuration changes do not re-import.
                    intent.action = null
                }
            }
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                val scheme = data.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") {
                    mainViewModel.handleIncomingShare(
                        textOrUrl = data.toString(),
                        fileUri = null,
                        fileName = null
                    )
                } else {
                    mainViewModel.handleIncomingShare(
                        textOrUrl = null,
                        fileUri = data,
                        fileName = resolveDisplayName(data)
                    )
                }
                intent.action = null
            }
        }
    }

    private fun extractSharedUri(intent: Intent): Uri? {
        val extraUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
        }
        if (extraUri != null) return extraUri
        return intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                }
        }.getOrNull() ?: uri.lastPathSegment
    }
}
