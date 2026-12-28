package com.example

import android.app.Application
import com.example.data.local.IronlockDatabase
import com.example.data.local.LockStateCache
import com.example.data.repository.IronlockRepository
import com.example.util.NotificationHelper

class AppContainer(application: Application) {
    val database: IronlockDatabase by lazy { IronlockDatabase.getInstance(application) }
    val stateCache: LockStateCache by lazy { LockStateCache(application) }
    val repository: IronlockRepository by lazy {
        IronlockRepository(
            context = application,
            dao = database.ironlockDao(),
            stateCache = stateCache,
        )
    }
}

class IronlockApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)
    }
}
