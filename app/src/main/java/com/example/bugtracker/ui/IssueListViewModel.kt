package com.example.bugtracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.bugtracker.BugTrackerApp
import com.example.bugtracker.data.IssueRepository
import com.example.bugtracker.data.local.Issue
import com.example.bugtracker.sync.SyncWorker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object WaitingForNetwork : SyncStatus
    data object Syncing : SyncStatus
    data class Retrying(val attempt: Int) : SyncStatus
    data object Synced : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

class IssueListViewModel(
    private val repository: IssueRepository,
    private val workManager: WorkManager,
) : ViewModel() {

    // WhileSubscribed(5s): collection stops while the app is in the background and
    // restarts on resume, but survives the brief gap of a rotation.
    val issues: StateFlow<List<Issue>> = repository.issues
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unsyncedCount: StateFlow<Int> = repository.unsyncedCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val syncStatus: StateFlow<SyncStatus> = workManager
        .getWorkInfosForUniqueWorkFlow(SyncWorker.UNIQUE_NAME)
        .map { infos -> (infos.firstOrNull { !it.state.isFinished } ?: infos.lastOrNull()).toStatus() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncStatus.Idle)

    fun syncNow() = SyncWorker.enqueue(workManager)

    fun delete(issue: Issue) = viewModelScope.launch { repository.delete(issue) }

    fun retry(issue: Issue) = viewModelScope.launch { repository.retry(issue) }

    private fun WorkInfo?.toStatus(): SyncStatus = when (this?.state) {
        null -> SyncStatus.Idle
        WorkInfo.State.RUNNING -> SyncStatus.Syncing
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
            if (runAttemptCount > 0) SyncStatus.Retrying(runAttemptCount) else SyncStatus.WaitingForNetwork
        WorkInfo.State.SUCCEEDED -> SyncStatus.Synced
        WorkInfo.State.FAILED -> SyncStatus.Failed(outputData.getString(SyncWorker.KEY_ERROR) ?: "Sync failed")
        WorkInfo.State.CANCELLED -> SyncStatus.Idle
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BugTrackerApp).container
                IssueListViewModel(container.repository, container.workManager)
            }
        }
    }
}
