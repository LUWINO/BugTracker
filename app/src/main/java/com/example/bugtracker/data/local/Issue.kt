package com.example.bugtracker.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class Priority { LOW, MEDIUM, HIGH, CRITICAL }

enum class Status { OPEN, IN_PROGRESS, RESOLVED, CLOSED }

/**
 * Tracks whether the server has seen the latest local version of a row.
 *  - SYNCED:  local row matches the server
 *  - PENDING: created or edited offline, waiting to be pushed
 *  - DELETED: deleted locally; kept as a tombstone until the server confirms
 *  - FAILED:  the server permanently rejected the change (e.g. HTTP 400)
 */
enum class SyncState { SYNCED, PENDING, DELETED, FAILED }

@Entity(tableName = "issues", indices = [Index("syncState")])
data class Issue(
    // Client-generated UUID so tickets created offline never collide.
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val priority: Priority = Priority.MEDIUM,
    val status: Status = Status.OPEN,
    // Epoch milliseconds.
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val syncState: SyncState = SyncState.PENDING,
    val syncError: String? = null,
)
