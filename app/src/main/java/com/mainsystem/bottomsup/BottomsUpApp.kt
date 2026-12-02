package com.mainsystem.bottomsup

import android.app.Application
import com.mainsystem.bottomsup.data.AppStore
import com.mainsystem.bottomsup.data.ContentRepository
import com.mainsystem.bottomsup.data.RemoteContentUpdater
import com.mainsystem.bottomsup.spectator.OnlineRoom
import com.mainsystem.bottomsup.spectator.SpectatorServer

class BottomsUpApp : Application() {
    lateinit var content: ContentRepository
        private set
    lateinit var store: AppStore
        private set
    val spectator: SpectatorServer by lazy { SpectatorServer(this) }
    val room: OnlineRoom by lazy { OnlineRoom(this) }

    override fun onCreate() {
        super.onCreate()
        store = AppStore(this)
        content = ContentRepository(this).also { it.load() }
        RemoteContentUpdater.check(this, content)
    }
}
