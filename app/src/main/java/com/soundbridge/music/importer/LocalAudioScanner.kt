package com.soundbridge.music.importer

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device audio files (MP3, FLAC, M4A, OGG, WAV) via Android MediaStore.
 */
class LocalAudioScanner(private val context: Context) {

    companion object {
        const val MIN_DURATION_MS = 10_000L
    }

    suspend fun scanAudioFiles(): List<ImportedTrack> =
        scanAudioCandidates().map { candidate ->
            ImportedTrack(
                title = candidate.title,
                artist = candidate.artist,
                album = candidate.album,
                durationMs = candidate.durationMs,
                source = MusicSource.LOCAL,
                sourceUri = candidate.contentUri,
                localContentUri = candidate.contentUri
            )
        }

    suspend fun scanAudioCandidates(): List<LocalAudioCandidate> = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<LocalAudioCandidate>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selectionParts = mutableListOf(
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            "${MediaStore.Audio.Media.DURATION} >= $MIN_DURATION_MS"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selectionParts += "${MediaStore.Audio.Media.IS_TRASHED} = 0"
            selectionParts += "${MediaStore.Audio.Media.IS_PENDING} = 0"
        }
        val selection = selectionParts.joinToString(" AND ")
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val displayName = if (displayNameCol >= 0) {
                    cursor.getString(displayNameCol)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val relativePath = if (relativePathCol >= 0) {
                    cursor.getString(relativePathCol)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                val title = when {
                    rawTitle.isNotBlank() && !rawTitle.equals("<unknown>", ignoreCase = true) -> rawTitle
                    !displayName.isNullOrBlank() -> displayName.substringBeforeLast('.').replace('_', ' ').ifBlank { "Untitled Track" }
                    else -> "Untitled Track"
                }
                val artist = cursor.getString(artistCol)
                    .orEmpty()
                    .takeIf { it != "<unknown>" && it.isNotBlank() }
                    ?: "Unknown Artist"
                val album = cursor.getString(albumCol)
                    .orEmpty()
                    .takeIf { it != "<unknown>" }
                    .orEmpty()
                val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                val contentUri = ContentUris.withAppendedId(collection, id).toString()

                candidates += LocalAudioCandidate(
                    id = id,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    contentUri = contentUri,
                    displayName = displayName,
                    relativePath = relativePath
                )
            }
        }

        candidates
    }
}
