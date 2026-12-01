package com.esnaipah.gymapp

import android.app.Application
import android.net.Uri
import com.esnaipah.gymapp.data.Repository
import com.esnaipah.gymapp.data.SettingsStore
import com.esnaipah.gymapp.data.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Contenidor senzill de dependències (sense frameworks d'injecció). */
class GymApp : Application() {
    lateinit var repo: Repository
        private set
    lateinit var settings: SettingsStore
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Fitxer obert des d'una altra app ("Obre amb Gymapp") pendent d'importar. */
    val pendingImport = MutableStateFlow<Uri?>(null)

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.create(this)
        repo = Repository(db)
        settings = SettingsStore(this)
        appScope.launch { repo.ensureSeeded() }
    }
}
