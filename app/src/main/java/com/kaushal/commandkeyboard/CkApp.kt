package com.kaushal.commandkeyboard

import android.app.Application
import com.kaushal.commandkeyboard.data.db.AppDatabase
import com.kaushal.commandkeyboard.data.repo.LibraryRepository
import com.kaushal.commandkeyboard.data.repo.SettingsRepository
import com.kaushal.commandkeyboard.settings.AppearanceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CkApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val library: LibraryRepository by lazy { LibraryRepository(database) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }

    override fun onCreate() {
        super.onCreate()
        CrashReport.install(this)
        AppearanceManager.applyAll(settings)
        appScope.launch(Dispatchers.IO) { library.seedDefaultCategoriesIfEmpty() }
    }
}

val android.content.Context.ckApp: CkApp get() = applicationContext as CkApp
