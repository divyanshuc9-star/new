package com.soundbridge.music.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.soundbridge.music.importer.MusicSource

class MusicConverters {
    @TypeConverter
    fun fromSource(source: MusicSource): String = source.name

    @TypeConverter
    fun toSource(value: String): MusicSource =
        runCatching { MusicSource.valueOf(value) }.getOrDefault(MusicSource.UNKNOWN)
}

@Database(
    entities = [TrackEntity::class, PlaylistEntity::class, PlaylistTrackCrossRef::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(MusicConverters::class)
abstract class SoundBridgeDatabase : RoomDatabase() {
    abstract fun dao(): SoundBridgeDao

    companion object {
        @Volatile
        private var instance: SoundBridgeDatabase? = null

        fun getInstance(context: Context): SoundBridgeDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SoundBridgeDatabase::class.java,
                    "soundbridge.db"
                ).build().also { instance = it }
            }
    }
}
