package com.example.bugtracker.data

import com.example.bugtracker.data.local.Issue
import com.example.bugtracker.data.local.IssueDao
import com.example.bugtracker.data.local.Priority
import com.example.bugtracker.data.local.Status
import com.example.bugtracker.data.local.SyncState
import com.example.bugtracker.data.remote.IssueApi
import com.example.bugtracker.data.remote.toDto
import com.example.bugtracker.data.remote.toEntity
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException

/** Result of one sync pass, consumed by SyncWorker to decide success / retry / failure. */
data class SyncReport(val errors: List<SyncError>) {
    val isSuccess get() = errors.isEmpty()
    val shouldRetry get() = errors.any { it.retryable }
    val firstMessage get() = errors.firstOrNull()?.message
}

/**
 * Single source of truth for issues. The UI only ever reads Room; the network is
 * used to push local changes and pull remote ones (offline-first).
 */
class IssueRepository(
    private val dao: IssueDao,
    private val api: IssueApi,
    private val prefs: SyncPrefs,
    private val onLocalChange: () -> Unit = {},
) {
    val issues: Flow<List<Issue>> = dao.observeAll()
    val unsyncedCount: Flow<Int> = dao.observeUnsyncedCount()

    suspend fun get(id: String): Issue? = dao.getById(id)

    // ---------- CRUD: always local first, then schedule a sync ----------

    suspend fun create(title: String, description: String, priority: Priority, status: Status): Issue {
        val issue = Issue(title = title.trim(), description = description.trim(), priority = priority, status = status)
        dao.insert(issue)
        onLocalChange()
        return issue
    }

    suspend fun update(issue: Issue) {
        dao.update(issue.copy(updatedAt = now(), syncState = SyncState.PENDING, syncError = null))
        onLocalChange()
    }

    /** Soft delete: the row stays as a DELETED tombstone until the server confirms. */
    suspend fun delete(issue: Issue) {
        dao.update(issue.copy(updatedAt = now(), syncState = SyncState.DELETED, syncError = null))
        onLocalChange()
    }

    /** Lets the user re-queue a change the server rejected, after fixing it. */
    suspend fun retry(issue: Issue) {
        dao.setSyncState(issue.id, SyncState.PENDING, null)
        onLocalChange()
    }

    // ---------- Bidirectional sync ----------

    suspend fun sync(): SyncReport {
        val errors = mutableListOf<SyncError>()
        errors += pushLocalChanges()
        // If we are offline there is no point trying to pull.
        if (errors.none { it is SyncError.Network }) {
            pullRemoteChanges()?.let { errors += it }
        }
        return SyncReport(errors)
    }

    /** Local -> server: send every PENDING row (PUT) and DELETED tombstone (DELETE). */
    private suspend fun pushLocalChanges(): List<SyncError> {
        val errors = mutableListOf<SyncError>()
        for (issue in dao.getUnsynced()) {
            val outcome = if (issue.syncState == SyncState.DELETED) {
                safeApiCall {
                    val response = api.deleteIssue(issue.id)
                    // 404 means the server never had this issue (created and deleted
                    // while offline) or another device already deleted it. Either way
                    // the goal is reached, so it must not be treated as a failure.
                    if (!response.isSuccessful && response.code() != HTTP_NOT_FOUND) {
                        throw HttpException(response)
                    }
                }
            } else {
                safeApiCall { api.putIssue(issue.id, issue.toDto()) }
            }

            when (outcome) {
                is Outcome.Success ->
                    if (issue.syncState == SyncState.DELETED) dao.purgeTombstone(issue.id)
                    else dao.markSynced(issue.id, issue.updatedAt)

                is Outcome.Failure -> {
                    errors += outcome.error
                    if (!outcome.error.retryable) {
                        // Permanent error: park the row so it is not retried forever.
                        dao.setSyncState(issue.id, SyncState.FAILED, outcome.error.message)
                    } else if (outcome.error is SyncError.Network) {
                        break // offline: the remaining rows would fail too
                    }
                    // Retryable rows stay PENDING/DELETED and go out on the next attempt.
                }
            }
        }
        return errors
    }

    /** Server -> local: apply changes made on other devices since the last pull. */
    private suspend fun pullRemoteChanges(): SyncError? =
        when (val outcome = safeApiCall { api.getIssues(prefs.lastRevision) }) {
            is Outcome.Failure -> outcome.error
            is Outcome.Success -> {
                for (remote in outcome.value) {
                    val local = dao.getById(remote.id)
                    val hasUnsyncedLocalEdit = local != null && local.syncState != SyncState.SYNCED
                    // Conflict: last write wins, using the edit timestamp.
                    if (hasUnsyncedLocalEdit && local.updatedAt >= remote.updatedAt) continue

                    if (remote.deleted) dao.deleteById(remote.id) else dao.upsert(remote.toEntity())
                }
                outcome.value.maxOfOrNull { it.revision }?.let {
                    if (it > prefs.lastRevision) prefs.lastRevision = it
                }
                null
            }
        }

    private fun now() = System.currentTimeMillis()

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
