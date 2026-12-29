package com.soundbridge.music.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistUrlParser
import com.soundbridge.music.ui.ImportStatus
import com.soundbridge.music.ui.theme.NothingBorder
import com.soundbridge.music.ui.theme.NothingElevated
import com.soundbridge.music.ui.theme.NothingMuted
import com.soundbridge.music.ui.theme.NothingRed
import com.soundbridge.music.ui.theme.NothingSurface
import com.soundbridge.music.ui.theme.NothingWhite

@Composable
fun ImportScreen(
    isBusy: Boolean,
    importStatus: ImportStatus?,
    onDismissStatus: () -> Unit,
    onImportFile: (Uri, String) -> Unit,
    onImportUrl: (String, String?) -> Unit,
    onImportRawText: (String, String, MusicSource) -> Unit,
    onAddDirectStream: (String, String?, String?) -> Unit,
    onSyncSelfHosted: (String, String, String) -> Unit,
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
    var streamUrlInput by remember { mutableStateOf("") }
    var streamTitleInput by remember { mutableStateOf("") }
    var streamArtistInput by remember { mutableStateOf("") }
    var serverUrlInput by remember { mutableStateOf("") }
    var serverUserInput by remember { mutableStateOf("") }
    var serverPassInput by remember { mutableStateOf("") }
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

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = NothingWhite,
        unfocusedBorderColor = NothingBorder,
        focusedContainerColor = NothingElevated,
        unfocusedContainerColor = NothingElevated,
        focusedTextColor = NothingWhite,
        unfocusedTextColor = NothingWhite,
        cursorColor = NothingRed
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = "SOURCE // BRIDGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted
                )
                Text(
                    text = "IMPORT",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NothingWhite
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(NothingElevated)
                    .border(1.dp, NothingBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("DRM SAFE", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
            }
        }

        if (importStatus != null) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (importStatus.isError) Color(0xFF2A0C0E) else NothingElevated,
                border = BorderStroke(1.dp, if (importStatus.isError || importStatus.isWarning) NothingRed else NothingBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = NothingRed
                            )
                        } else {
                            LedDot(
                                color = if (importStatus.isError || importStatus.isWarning) NothingRed else NothingWhite,
                                size = 8.dp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = importStatus.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = NothingWhite,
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
                                    tint = NothingMuted,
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
                                Text("VIEW PLAYLISTS →", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
                            }
                        }
                    }
                }
            }
        }

        // 01 // Amazon Music / Streaming URL
        NothingImportCard(
            code = "01 // AMAZON URL",
            showRedDot = true,
            subtitle = "Paste a public Amazon Music link or share straight from Amazon Music."
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("PLAYLIST OR TRACK URL", style = MaterialTheme.typography.labelSmall) },
                placeholder = { Text("PASTE LINK HERE", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = fieldColors,
                trailingIcon = {
                    if (urlInput.isNotBlank()) {
                        IconButton(onClick = { urlInput = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear URL", tint = NothingMuted)
                        }
                    } else {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let {
                                urlInput = it
                            }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL", tint = NothingWhite)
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
                    Text("DETECTED:", style = MaterialTheme.typography.labelSmall, color = NothingMuted)
                    SourceBadge(source = detectedSource)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = playlistNameInput,
                onValueChange = { playlistNameInput = it },
                label = { Text("CUSTOM NAME (OPTIONAL)", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = fieldColors,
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
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.Black
                    )
                } else {
                    Icon(Icons.Rounded.Link, contentDescription = null)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isBusy) "IMPORTING..." else "IMPORT & LINK URL →",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "TIP: Private Amazon Music playlists cannot be read from a URL. Export CSV/M3U/JSON or paste tracklist below.",
                style = MaterialTheme.typography.labelSmall,
                color = NothingMuted
            )
        }

        // 02 // Direct Audio Stream URL
        NothingImportCard(
            code = "02 // DIRECT STREAM URL",
            showRedDot = true,
            subtitle = "Play MP3, FLAC, M4A, OGG, WAV, or HLS (.m3u8) URLs directly inside Media3."
        ) {
            OutlinedTextField(
                value = streamUrlInput,
                onValueChange = { streamUrlInput = it },
                label = { Text("AUDIO STREAM URL", style = MaterialTheme.typography.labelSmall) },
                placeholder = { Text("https://.../song.mp3 or .m3u8", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = fieldColors,
                trailingIcon = {
                    if (streamUrlInput.isNotBlank()) {
                        IconButton(onClick = { streamUrlInput = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear stream URL", tint = NothingMuted)
                        }
                    } else {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let {
                                streamUrlInput = it
                            }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste stream URL", tint = NothingWhite)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = streamTitleInput,
                    onValueChange = { streamTitleInput = it },
                    label = { Text("TITLE (OPT)", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = streamArtistInput,
                    onValueChange = { streamArtistInput = it },
                    label = { Text("ARTIST (OPT)", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    onAddDirectStream(
                        streamUrlInput,
                        streamTitleInput.takeIf { it.isNotBlank() },
                        streamArtistInput.takeIf { it.isNotBlank() }
                    )
                },
                enabled = !isBusy && streamUrlInput.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Link, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("PLAY & SAVE STREAM →", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }

        // 03 // Self-Hosted Server (Subsonic / Navidrome)
        NothingImportCard(
            code = "03 // SELF-HOSTED SERVER",
            showRedDot = false,
            subtitle = "Connect Navidrome, Subsonic, Airsonic, or Gonic to stream your own library directly."
        ) {
            OutlinedTextField(
                value = serverUrlInput,
                onValueChange = { serverUrlInput = it },
                label = { Text("SERVER URL", style = MaterialTheme.typography.labelSmall) },
                placeholder = { Text("https://music.yourdomain.com", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = serverUserInput,
                    onValueChange = { serverUserInput = it },
                    label = { Text("USERNAME", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = serverPassInput,
                    onValueChange = { serverPassInput = it },
                    label = { Text("PASSWORD", style = MaterialTheme.typography.labelSmall) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    onSyncSelfHosted(serverUrlInput, serverUserInput, serverPassInput)
                },
                enabled = !isBusy && serverUrlInput.isNotBlank() && serverUserInput.isNotBlank() && serverPassInput.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, NothingBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, tint = NothingWhite)
                Spacer(Modifier.width(8.dp))
                Text("CONNECT & SYNC LIBRARY", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
            }
        }

        // 04 // Paste Tracklist
        NothingImportCard(
            code = "04 // TEXT / CSV / M3U / JSON",
            showRedDot = false,
            subtitle = "Auto-detects 'Artist - Title' lines, CSV/TSV, M3U8, or JSON."
        ) {
            OutlinedTextField(
                value = pasteNameInput,
                onValueChange = { pasteNameInput = it },
                label = { Text("PLAYLIST NAME", style = MaterialTheme.typography.labelSmall) },
                placeholder = { Text("MY AMAZON PLAYLIST", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = fieldColors,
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
                    val selected = pasteSource == source
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) NothingWhite else Color.Transparent)
                            .border(1.dp, if (selected) NothingWhite else NothingBorder, RoundedCornerShape(999.dp))
                            .clickable { pasteSource = source }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = source.shortLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.Black else NothingMuted
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pasteTextInput,
                onValueChange = { pasteTextInput = it },
                label = { Text("TRACKLIST", style = MaterialTheme.typography.labelSmall) },
                placeholder = { Text("The Weeknd - Blinding Lights\nDua Lipa - Levitating", style = MaterialTheme.typography.labelSmall) },
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(18.dp),
                colors = fieldColors,
                trailingIcon = {
                    if (pasteTextInput.isNotBlank()) {
                        IconButton(onClick = { pasteTextInput = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear tracklist", tint = NothingMuted)
                        }
                    } else {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotBlank() }?.let {
                                pasteTextInput = it
                            }
                        }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste tracklist", tint = NothingWhite)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val name = pasteNameInput.trim().ifBlank { "${pasteSource.displayName} Playlist" }
                    onImportRawText(name, pasteTextInput, pasteSource)
                },
                enabled = !isBusy && pasteTextInput.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, NothingBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = NothingWhite)
                Spacer(Modifier.width(8.dp))
                Text("PARSE & MATCH TRACKLIST", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
            }
        }

        // 03 // File Picker
        NothingImportCard(
            code = "03 // PICK FILE",
            showRedDot = false,
            subtitle = "CSV, TSV, M3U/M3U8, JSON, or TXT exports."
        ) {
            OutlinedButton(
                onClick = {
                    filePicker.launch(arrayOf("text/*", "application/json", "audio/x-mpegurl", "*/*"))
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, NothingBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = NothingWhite)
                Spacer(Modifier.width(8.dp))
                Text("SELECT PLAYLIST FILE", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
            }
        }

        // 04 // Device Scan
        NothingImportCard(
            code = "04 // DEVICE AUDIO",
            showRedDot = false,
            subtitle = "Scan MP3, FLAC, M4A, OGG, WAV and auto-match playlists."
        ) {
            if (!permissionDeniedBanner.isNullOrBlank()) {
                Text(
                    text = permissionDeniedBanner.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingRed,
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
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("SCAN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRematchLocal,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, NothingBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = NothingWhite)
                    Spacer(Modifier.width(6.dp))
                    Text("RE-MATCH", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
                }
            }
        }

        // 05 // Demo Samples
        NothingImportCard(
            code = "05 // SAMPLES",
            showRedDot = false,
            subtitle = "Load example Amazon Music & Spotify playlists."
        ) {
            OutlinedButton(
                onClick = onLoadSamples,
                enabled = !isBusy,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, NothingBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NothingWhite)
                Spacer(Modifier.width(8.dp))
                Text("LOAD DEMO PLAYLISTS", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
            }
        }

        Spacer(modifier = Modifier.height(120.dp))
    }
}

@Composable
private fun NothingImportCard(
    code: String,
    showRedDot: Boolean,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NothingSurface,
        border = BorderStroke(1.dp, NothingBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.titleMedium,
                    color = NothingWhite
                )
                if (showRedDot) {
                    LedDot(color = NothingRed, size = 7.dp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NothingMuted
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
