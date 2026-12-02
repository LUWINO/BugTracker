package com.example.bugtracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bugtracker.data.local.Issue
import com.example.bugtracker.data.local.SyncState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateFormat = DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm").withZone(ZoneId.systemDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueListScreen(
    viewModel: IssueListViewModel,
    onAdd: () -> Unit,
    onOpen: (Issue) -> Unit,
) {
    // Lifecycle-aware: stops collecting when the screen is not visible.
    val issues by viewModel.issues.collectAsStateWithLifecycle()
    val unsynced by viewModel.unsyncedCount.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(syncStatus) {
        (syncStatus as? SyncStatus.Failed)?.let { snackbar.showSnackbar("Sync failed: ${it.message}") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bug Tracker") },
                actions = { TextButton(onClick = viewModel::syncNow) { Text("Sync now") } },
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = onAdd) { Text("+", style = MaterialTheme.typography.headlineSmall) } },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SyncBanner(syncStatus, unsynced)
            if (issues.isEmpty()) {
                Text(
                    "No issues yet. Tap + to report one. It works offline too.",
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(issues, key = { it.id }) { issue ->
                    IssueCard(issue, onOpen = { onOpen(issue) }, onDelete = { viewModel.delete(issue) }, onRetry = { viewModel.retry(issue) })
                }
            }
        }
    }
}

@Composable
private fun SyncBanner(status: SyncStatus, unsynced: Int) {
    val text = when (status) {
        SyncStatus.Idle, SyncStatus.Synced -> if (unsynced == 0) "All changes synced" else "$unsynced change(s) not synced"
        SyncStatus.WaitingForNetwork -> "Offline: $unsynced change(s) will sync when you reconnect"
        SyncStatus.Syncing -> "Syncing…"
        is SyncStatus.Retrying -> "Sync failed, retrying automatically (attempt ${status.attempt + 1})"
        is SyncStatus.Failed -> "Sync stopped: ${status.message}. Tap Sync now to try again."
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun IssueCard(issue: Issue, onOpen: () -> Unit, onDelete: () -> Unit, onRetry: () -> Unit) {
    val failed = issue.syncState == SyncState.FAILED
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        colors = if (failed) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(issue.title, style = MaterialTheme.typography.titleMedium)
            if (issue.description.isNotBlank()) {
                Text(issue.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = {}, label = { Text(issue.priority.name) })
                Spacer(Modifier.width(6.dp))
                AssistChip(onClick = {}, label = { Text(issue.status.name.replace('_', ' ')) })
                Spacer(Modifier.width(6.dp))
                Text(
                    when (issue.syncState) {
                        SyncState.SYNCED -> "Synced"
                        SyncState.PENDING -> "Pending"
                        SyncState.DELETED -> "Deleting"
                        SyncState.FAILED -> "Failed"
                    },
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text("Created ${dateFormat.format(Instant.ofEpochMilli(issue.createdAt))}", style = MaterialTheme.typography.labelSmall)
            if (failed) Text(issue.syncError.orEmpty(), style = MaterialTheme.typography.bodySmall)
            Row {
                if (failed) TextButton(onClick = onRetry) { Text("Retry sync") }
                TextButton(onClick = onDelete) { Text("Delete") }
            }
        }
    }
}
