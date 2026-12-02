package com.example.bugtracker.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.bugtracker.BugTrackerApp
import com.example.bugtracker.data.IssueRepository
import com.example.bugtracker.data.local.Priority
import com.example.bugtracker.data.local.Status
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Holds the in-progress (not yet saved) issue form.
 *
 * Every field lives in SavedStateHandle, so the draft survives:
 *  - configuration changes such as rotation (the ViewModel itself is retained), and
 *  - process death while the app is paused in the background (the handle is
 *    written to the saved-instance-state Bundle and restored on return).
 * Once the user taps Save the issue is written to Room as PENDING, so it is
 * never held only in memory while waiting for the network.
 */
class EditIssueViewModel(
    private val state: SavedStateHandle,
    private val repository: IssueRepository,
    private val issueId: String?, // null = creating a new issue
) : ViewModel() {

    val title: StateFlow<String> = state.getStateFlow(KEY_TITLE, "")
    val description: StateFlow<String> = state.getStateFlow(KEY_DESCRIPTION, "")
    val priority: StateFlow<String> = state.getStateFlow(KEY_PRIORITY, Priority.MEDIUM.name)
    val status: StateFlow<String> = state.getStateFlow(KEY_STATUS, Status.OPEN.name)
    val error: StateFlow<String?> = state.getStateFlow(KEY_ERROR, null)

    val isNew get() = issueId == null

    init {
        // Load from Room only the first time; after rotation/process death the
        // restored draft (possibly with unsaved edits) must win.
        if (issueId != null && state.get<Boolean>(KEY_LOADED) != true) {
            viewModelScope.launch {
                repository.get(issueId)?.let {
                    state[KEY_TITLE] = it.title
                    state[KEY_DESCRIPTION] = it.description
                    state[KEY_PRIORITY] = it.priority.name
                    state[KEY_STATUS] = it.status.name
                }
                state[KEY_LOADED] = true
            }
        }
    }

    fun onTitleChange(value: String) {
        state[KEY_TITLE] = value
        if (value.isNotBlank()) state[KEY_ERROR] = null
    }

    fun onDescriptionChange(value: String) { state[KEY_DESCRIPTION] = value }
    fun onPriorityChange(value: Priority) { state[KEY_PRIORITY] = value.name }
    fun onStatusChange(value: Status) { state[KEY_STATUS] = value.name }

    fun save(onSaved: () -> Unit) {
        if (title.value.isBlank()) {
            state[KEY_ERROR] = "Title is required"
            return
        }
        val priority = Priority.valueOf(priority.value)
        val status = Status.valueOf(status.value)
        viewModelScope.launch {
            try {
                if (issueId == null) {
                    repository.create(title.value, description.value, priority, status)
                } else {
                    val original = repository.get(issueId)
                    if (original == null) {
                        // Deleted on another device while we were editing: keep the work as a new issue.
                        repository.create(title.value, description.value, priority, status)
                    } else {
                        repository.update(
                            original.copy(
                                title = title.value.trim(),
                                description = description.value.trim(),
                                priority = priority,
                                status = status,
                            )
                        )
                    }
                }
                onSaved()
            } catch (e: Exception) {
                // e.g. disk full: keep the draft and tell the user instead of crashing.
                state[KEY_ERROR] = "Could not save: ${e.message}"
            }
        }
    }

    companion object {
        private const val KEY_TITLE = "title"
        private const val KEY_DESCRIPTION = "description"
        private const val KEY_PRIORITY = "priority"
        private const val KEY_STATUS = "status"
        private const val KEY_ERROR = "error"
        private const val KEY_LOADED = "loaded"

        fun factory(issueId: String?) = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as BugTrackerApp).container
                EditIssueViewModel(createSavedStateHandle(), container.repository, issueId)
            }
        }
    }
}
