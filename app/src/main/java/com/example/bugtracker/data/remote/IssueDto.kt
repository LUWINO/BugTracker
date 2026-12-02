package com.example.bugtracker.data.remote

import com.example.bugtracker.data.local.Issue
import com.example.bugtracker.data.local.Priority
import com.example.bugtracker.data.local.Status
import com.example.bugtracker.data.local.SyncState

/** Network representation of an issue. Kept separate from the Room entity. */
data class IssueDto(
    val id: String,
    val title: String,
    val description: String,
    val priority: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    // Set by the server: increases on every change, used for incremental pulls.
    val revision: Long = 0,
    val deleted: Boolean = false,
)

fun Issue.toDto() = IssueDto(
    id = id,
    title = title,
    description = description,
    priority = priority.name,
    status = status.name,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun IssueDto.toEntity() = Issue(
    id = id,
    title = title,
    description = description,
    priority = enumValueOrDefault(priority, Priority.MEDIUM),
    status = enumValueOrDefault(status, Status.OPEN),
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncState = SyncState.SYNCED,
)

private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
