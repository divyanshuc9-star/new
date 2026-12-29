package com.soundbridge.music.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.soundbridge.music.importer.MusicSource
import kotlinx.coroutines.flow.Flow

@Dao
interface SoundBridgeDao {

    @Query("SELECT * FROM tracks ORDER BY addedAtEpochMs DESC, title ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE source = :source ORDER BY title ASC")
    fun observeTracksBySource(source: MusicSource): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE localContentUri IS NOT NULL")
    suspend fun getLocalPlayableTracks(): List<TrackEntity>

    @Query("SELECT * FROM tracks")
    suspend fun getAllTracksOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE LOWER(title) = LOWER(:title) AND LOWER(artist) = LOWER(:artist) LIMIT 1")
    suspend fun findTrackByTitleAndArtist(title: String, artist: String): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTracks(tracks: List<TrackEntity>): List<Long>

    @Query("UPDATE tracks SET localContentUri = :localUri, matchConfidence = :confidence WHERE id = :trackId")
    suspend fun updateLocalMatch(trackId: Long, localUri: String, confidence: Float)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTrackCrossRef(crossRef: PlaylistTrackCrossRef)

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAtEpochMs DESC")
    fun observePlaylistsWithTracks(): Flow<List<PlaylistWithTracks>>

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun countTracks(): Int
}
