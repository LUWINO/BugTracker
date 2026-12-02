package com.example.bugtracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.bugtracker.ui.EditIssueScreen
import com.example.bugtracker.ui.EditIssueViewModel
import com.example.bugtracker.ui.IssueListScreen
import com.example.bugtracker.ui.IssueListViewModel
import com.example.bugtracker.ui.theme.BugTrackerTheme

private const val NEW_ISSUE = "__new__"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BugTrackerTheme {
                BugTrackerNavigation()
            }
        }
    }
}

@Composable
private fun BugTrackerNavigation() {
    // rememberSaveable: the open screen survives rotation and process death.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    val current = editing
    if (current == null) {
        IssueListScreen(
            viewModel = viewModel(factory = IssueListViewModel.Factory),
            onAdd = { editing = NEW_ISSUE },
            onOpen = { editing = it.id },
        )
    } else {
        BackHandler { editing = null }
        val issueId = current.takeUnless { it == NEW_ISSUE }
        EditIssueScreen(
            viewModel = viewModel(key = "edit-$current", factory = EditIssueViewModel.factory(issueId)),
            onDone = { editing = null },
        )
    }
}
