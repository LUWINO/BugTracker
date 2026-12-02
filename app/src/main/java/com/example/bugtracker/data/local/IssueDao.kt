package com.example.bugtracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface IssueDao {

    // READ: observable list; tombstoned rows are hidden from the UI.
    @Query("SELECT * FROM issues WHERE syncState != 'DELETED' ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Issue>>

    @Query("SELECT * FROM issues WHERE id = :id")
    suspend fun getById(id: String): Issue?

    // CREATE
    @Insert
    suspend fun insert(issue: Issue)

    // UPDATE (also used to mark a row DELETED, i.e. a soft delete)
    @Update
    suspend fun update(issue: Issue)

    // Used when applying rows pulled from the server.
    @Upsert
    suspend fun upsert(issue: Issue)

    // DELETE (hard delete, once the server has confirmed it)
    @Query("DELETE FROM issues WHERE id = :id")
    suspend fun deleteById(id: String)

    // ---- Sync bookkeeping ----

    @Query("SELECT * FROM issues WHERE syncState IN ('PENDING', 'DELETED') ORDER BY updatedAt")
    suspend fun getUnsynced(): List<Issue>

    @Query("SELECT COUNT(*) FROM issues WHERE syncState != 'SYNCED'")
    fun observeUnsyncedCount(): Flow<Int>

    /**
     * Marks a row synced only if the user has not edited it again while the
     * upload was in flight. Otherwise the newer edit stays PENDING.
     */
    @Query("UPDATE issues SET syncState = 'SYNCED', syncError = NULL WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(id: String, updatedAt: Long)

    @Query("DELETE FROM issues WHERE id = :id AND syncState = 'DELETED'")
    suspend fun purgeTombstone(id: String)

    @Query("UPDATE issues SET syncState = :state, syncError = :error WHERE id = :id")
    suspend fun setSyncState(id: String, state: SyncState, error: String?)
}
