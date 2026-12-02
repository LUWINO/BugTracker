package com.example.bugtracker

import android.app.Application
import android.content.Context
import androidx.work.WorkManager
import com.example.bugtracker.data.IssueRepository
import com.example.bugtracker.data.SyncPrefs
import com.example.bugtracker.data.local.AppDatabase
import com.example.bugtracker.data.remote.ApiClient
import com.example.bugtracker.sync.SyncWorker

/** Simple manual dependency container (no DI framework needed for this size). */
class AppContainer(context: Context) {
    val workManager: WorkManager = WorkManager.getInstance(context)
    private val database = AppDatabase.build(context)
    private val api = ApiClient.create(BuildConfig.API_BASE_URL)

    val repository = IssueRepository(
        dao = database.issueDao(),
        api = api,
        prefs = SyncPrefs(context),
        onLocalChange = { SyncWorker.enqueue(workManager) },
    )
}

class BugTrackerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Push anything left unsynced from a previous session, then keep pulling periodically.
        SyncWorker.enqueue(container.workManager)
        SyncWorker.schedulePeriodic(container.workManager)
    }
}
