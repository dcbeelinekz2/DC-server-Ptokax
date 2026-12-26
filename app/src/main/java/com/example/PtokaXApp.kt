package com.example

import android.app.Application
import com.example.data.HubRepository
import com.example.data.PtokaXDatabase
import com.example.server.PtokaXHubServer

class PtokaXApp : Application() {
    lateinit var database: PtokaXDatabase
        private set
    lateinit var repository: HubRepository
        private set
    lateinit var hubServer: PtokaXHubServer
        private set

    override fun onCreate() {
        super.onCreate()
        database = PtokaXDatabase.getInstance(this)
        repository = HubRepository(this, database)
        hubServer = PtokaXHubServer(repository)
    }
}
