package com.example.bugtracker.data

import com.example.bugtracker.data.local.Issue
import com.example.bugtracker.data.local.IssueDao
import com.example.bugtracker.data.local.Priority
import com.example.bugtracker.data.local.Status
import com.example.bugtracker.data.local.SyncState
import kotlinx.coroutines.flow.Flow

/**
 * Single source of truth for issues. The UI only ever reads Room.
 * Changes are recorded as PENDING / DELETED so a later sync step can push them.
 */
class IssueRepository(private val dao: IssueDao) {

    val issues: Flow<List<Issue>> = dao.observeAll()

    suspend fun get(id: String): Issue? = dao.getById(id)

    suspend fun create(title: String, description: String, priority: Priority, status: Status): Issue {
        val issue = Issue(title = title.trim(), description = description.trim(), priority = priority, status = status)
        dao.insert(issue)
        return issue
    }

    suspend fun update(issue: Issue) =
        dao.update(issue.copy(updatedAt = now(), syncState = SyncState.PENDING, syncError = null))

    /** Soft delete: the row stays as a DELETED tombstone until the server confirms. */
    suspend fun delete(issue: Issue) =
        dao.update(issue.copy(updatedAt = now(), syncState = SyncState.DELETED, syncError = null))

    private fun now() = System.currentTimeMillis()
}
