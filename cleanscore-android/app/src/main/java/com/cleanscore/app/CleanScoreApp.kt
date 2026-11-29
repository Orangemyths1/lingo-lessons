package com.cleanscore.app

import android.app.Application
import com.cleanscore.app.audio.SoundManager
import com.cleanscore.app.billing.ProManager
import com.cleanscore.app.data.AppDatabase
import com.cleanscore.app.data.Repository
import com.cleanscore.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** Manual DI container: everything is local, so a handful of singletons is all we need. */
class AppContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val database = AppDatabase.build(app)
    val repository = Repository(database)
    val settings = SettingsStore(app)
    val proManager = ProManager(app, settings, appScope)
    val sounds = SoundManager(app, appScope)
}

class CleanScoreApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.settings.settings
            .onEach { container.sounds.enabled = it.soundEnabled }
            .launchIn(container.appScope)
        container.appScope.launch(Dispatchers.IO) { container.repository.seedPresetsIfEmpty() }
        container.proManager.start()
    }
}
