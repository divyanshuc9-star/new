package com.soundbridge.music.importer

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device audio files (MP3, FLAC, M4A, OGG, WAV) via Android MediaStore.
 */
class LocalAudioScanner(private val context: Context) {

    suspend fun scanAudioFiles(): List<ImportedTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<ImportedTrack>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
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

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val title = cursor.getString(titleCol).orEmpty().ifBlank { "Untitled Track" }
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

                tracks += ImportedTrack(
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    source = MusicSource.LOCAL,
                    sourceUri = contentUri,
                    localContentUri = contentUri
                )
            }
        }

        tracks
    }
}
