package com.soundbridge.music.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistUrlParser
import com.soundbridge.music.ui.ImportStatus

@Composable
fun ImportScreen(
    isBusy: Boolean,
    importStatus: ImportStatus?,
    onDismissStatus: () -> Unit,
    onImportFile: (Uri, String) -> Unit,
    onImportUrl: (String, String?) -> Unit,
    onImportRawText: (String, String, MusicSource) -> Unit,
    onScanLocalAudio: () -> Unit,
    onRematchLocal: () -> Unit,
    onLoadSamples: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onPermissionDenied: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var urlInput by remember { mutableStateOf("") }
    var playlistNameInput by remember { mutableStateOf("") }
    var pasteNameInput by remember { mutableStateOf("") }
    var pasteTextInput by remember { mutableStateOf("") }
    var pasteSource by remember { mutableStateOf(MusicSource.AMAZON_MUSIC) }
    var permissionDeniedBanner by remember { mutableStateOf<String?>(null) }

    val detectedSource = remember(urlInput) {
        if (urlInput.isBlank()) MusicSource.UNKNOWN else PlaylistUrlParser.detectSource(urlInput)
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri) ?: "imported_playlist"
            onImportFile(uri, fileName)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedBanner = null
            onScanLocalAudio()
        } else {
            val msg = "Audio permission is needed to scan MP3/FLAC/M4A/WAV files on your phone and match them to your Amazon Music playlist."
            permissionDeniedBanner = msg
            onPermissionDenied(msg)
        }
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Import Music",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Bring your Amazon Music, Spotify, Apple Music, or YouTube Music playlists into SoundBridge. Because streaming audio is DRM-protected, SoundBridge imports playlist metadata and matches tracks to your local audio files for offline playback.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (importStatus != null) {
            val containerColor = when {
                importStatus.isError -> MaterialTheme.colorScheme.errorContainer
                importStatus.isWarning -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            }
            val contentColor = when {
                importStatus.isError -> MaterialTheme.colorScheme.onErrorContainer
                importStatus.isWarning -> MaterialTheme.colorScheme.onSecondaryContainer
                else -> MaterialTheme.colorScheme.onPrimaryContainer
            }
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = containerColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = contentColor
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            text = importStatus.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isBusy) {
                            IconButton(
                                onClick = onDismissStatus,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = contentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                    if (!isBusy && !importStatus.isError) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onOpenPlaylists) {
                                Text("View Playlists", color = contentColor)
                            }
                        }
                    }
                }
            }
        }

        // 1. Amazon Music / Streaming URL Link Import (also works via Share Sheet!)
        ImportCard(
            title = "Import Amazon Music / Playlist URL",
            subtitle = "Paste a public Amazon Music link (music.amazon.com, .in, .co.uk, amzn.to) or share straight from the Amazon Music app to SoundBridge.",
            icon = Icons.Rounded.Link
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("Playlist or Track URL") },
                placeholder = { Text("Paste link here") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = {
                    if (urlInput.isNotBlank()) {
                        IconButton(onClick = { urlInput = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear URL")
                        }
                    } else {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let {
                                urlInput = it
                            }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (urlInput.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Detected:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SourceBadge(source = detectedSource)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = playlistNameInput,
                onValueChange = { playlistNameInput = it },
                label = { Text("Custom Name (optional)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val toImport = urlInput
                    val customName = playlistNameInput.takeIf { it.isNotBlank() }
                    onImportUrl(toImport, customName)
                },
                enabled = !isBusy && urlInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Rounded.Link, contentDescription = null)
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isBusy) "Importing..." else "Import & Link URL")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Tip: Private Amazon Music playlists cannot be read from a URL. Export as CSV/M3U/JSON (e.g. via TuneMyMusic or Soundiiz) or paste the tracklist below.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 2. Paste Tracklist (Plain Text / CSV / M3U / JSON)
        ImportCard(
            title = "Paste Tracklist (Text / CSV / M3U / JSON)",
            subtitle = "Auto-detects 'Artist - Title' lines, CSV/TSV exports, M3U/M3U8, or JSON tracklists.",
            icon = Icons.Rounded.EditNote
        ) {
            OutlinedTextField(
                value = pasteNameInput,
                onValueChange = { pasteNameInput = it },
                label = { Text("Playlist Name") },
                placeholder = { Text("My Amazon Music Playlist") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    MusicSource.AMAZON_MUSIC,
                    MusicSource.SPOTIFY,
                    MusicSource.APPLE_MUSIC,
                    MusicSource.YOUTUBE_MUSIC,
                    MusicSource.LOCAL
                ).forEach { source ->
                    FilterChip(
                        selected = pasteSource == source,
                        onClick = { pasteSource = source },
                        label = { Text(source.shortLabel) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pasteTextInput,
                onValueChange = { pasteTextInput = it },
                label = { Text("Tracklist") },
                placeholder = { Text("The Weeknd - Blinding Lights\nDua Lipa - Levitating") },
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(12.dp),
                trailingIcon = {
                    if (pasteTextInput.isNotBlank()) {
                        IconButton(onClick = { pasteTextInput = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear tracklist")
                        }
                    } else {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let {
                                pasteTextInput = it
                            }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste tracklist")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val name = pasteNameInput.trim().ifBlank { "${pasteSource.displayName} Playlist" }
                    onImportRawText(name, pasteTextInput, pasteSource)
                },
                enabled = !isBusy && pasteTextInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Import & Match Tracklist")
            }
        }

        // 3. File Import (CSV / TSV / M3U / JSON / TXT)
        ImportCard(
            title = "Import Playlist File (CSV / M3U / JSON / TXT)",
            subtitle = "Works with Amazon Music, TuneMyMusic, Soundiiz, Spotify (Exportify), Apple Music, and M3U8 exports.",
            icon = Icons.Rounded.UploadFile
        ) {
            Button(
                onClick = {
                    filePicker.launch(arrayOf("text/*", "application/json", "audio/x-mpegurl", "*/*"))
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Pick CSV, M3U, JSON, or TXT File")
            }
        }

        // 4. Local Device Audio Scan & Fuzzy Matching
        ImportCard(
            title = "Scan Local Audio (MediaStore)",
            subtitle = "Index MP3, FLAC, M4A, OGG, and WAV files on your phone and auto-match imported playlists.",
            icon = Icons.Rounded.FolderOpen
        ) {
            if (!permissionDeniedBanner.isNullOrBlank()) {
                Text(
                    text = permissionDeniedBanner.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { permissionLauncher.launch(audioPermission) },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Device")
                }
                OutlinedButton(
                    onClick = onRematchLocal,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Re-Match")
                }
            }
        }

        // 5. Quick Demo Samples
        ImportCard(
            title = "Try Sample Imports",
            subtitle = "Load example Amazon Music & Spotify playlists instantly to explore matching and local queue playback.",
            icon = Icons.Rounded.AutoAwesome
        ) {
            OutlinedButton(
                onClick = onLoadSamples,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Load Sample Amazon & Spotify Playlists")
            }
        }

        Spacer(modifier = Modifier.height(110.dp))
    }
}

@Composable
private fun ImportCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
    }
    return uri.lastPathSegment
}
