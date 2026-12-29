package com.soundbridge.music.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistUrlParser

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["title", "artist"]),
        Index(value = ["source"])
    ]
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val isrc: String? = null,
    val source: MusicSource = MusicSource.UNKNOWN,
    val sourceUri: String? = null,
    val localContentUri: String? = null,
    val matchConfidence: Float = 0f,
    val addedAtEpochMs: Long = System.currentTimeMillis()
) {
    val isPlayableLocally: Boolean
        get() = !localContentUri.isNullOrBlank()

    val isDirectStream: Boolean
        get() = localContentUri.isNullOrBlank() && PlaylistUrlParser.isDirectAudioUrl(sourceUri)

    val playableUri: String?
        get() = localContentUri?.takeIf { it.isNotBlank() }
            ?: sourceUri?.takeIf { PlaylistUrlParser.isDirectAudioUrl(it) }

    val isPlayableInApp: Boolean
        get() = !playableUri.isNullOrBlank()
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val source: MusicSource = MusicSource.UNKNOWN,
    val sourceUrl: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trackId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int = 0
)

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = PlaylistTrackCrossRef::class,
            parentColumn = "playlistId",
            entityColumn = "trackId"
        )
    )
    val tracks: List<TrackEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "playlistId"
    )
    val crossRefs: List<PlaylistTrackCrossRef>
) {
    val orderedTracks: List<TrackEntity>
        get() {
            if (crossRefs.isEmpty()) return tracks
            val positions = crossRefs.associate { it.trackId to it.position }
            return tracks.sortedBy { positions[it.id] ?: Int.MAX_VALUE }
        }

    val localMatchedCount: Int get() = tracks.count { it.isPlayableLocally }
    val matchRatio: Float
        get() = if (tracks.isEmpty()) 0f else localMatchedCount.toFloat() / tracks.size.toFloat()
}
