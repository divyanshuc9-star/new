package com.soundbridge.music

import android.app.Application
import com.soundbridge.music.data.LibraryRepository
import com.soundbridge.music.data.SoundBridgeDatabase
import com.soundbridge.music.player.HybridPlaybackController

class SoundBridgeApplication : Application() {

    lateinit var database: SoundBridgeDatabase
        private set

    lateinit var repository: LibraryRepository
        private set

    lateinit var playbackController: HybridPlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        database = SoundBridgeDatabase.getInstance(this)
        repository = LibraryRepository(this, database.dao())
        playbackController = HybridPlaybackController(this)
        playbackController.connect()
    }
}
