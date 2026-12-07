package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.UiState
import com.example.data.model.WatchRoom
import com.example.data.repository.WatchPartyRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LobbyActionState(
    val isBusy: Boolean = false,
    val errorMessage: String? = null
)

class LobbyViewModel(
    private val repository: WatchPartyRepository
) : ViewModel() {

    val roomsState: StateFlow<UiState<List<WatchRoom>>> = repository.observeUserRooms()
        .map<List<WatchRoom>, UiState<List<WatchRoom>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(root.message ?: "Unable to load your watch rooms."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _actionState = MutableStateFlow(LobbyActionState())
    val actionState: StateFlow<LobbyActionState> = _actionState.asStateFlow()

    fun displayName(): String = repository.currentDisplayName()

    fun clearError() {
        _actionState.value = _actionState.value.copy(errorMessage = null)
    }

    fun createRoom(title: String, onCreated: (String) -> Unit) {
        if (_actionState.value.isBusy) return
        _actionState.value = LobbyActionState(isBusy = true, errorMessage = null)
        viewModelScope.launch {
            val result = repository.createRoom(title)
            result.fold(
                onSuccess = { code ->
                    _actionState.value = LobbyActionState(isBusy = false)
                    onCreated(code)
                },
                onFailure = { err ->
                    _actionState.value = LobbyActionState(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Failed to create room."
                    )
                }
            )
        }
    }

    fun joinRoom(roomCode: String, onJoined: (String) -> Unit) {
        if (_actionState.value.isBusy) return
        val clean = roomCode.filter { it.isDigit() }
        if (clean.length != 6) {
            _actionState.value = LobbyActionState(
                isBusy = false,
                errorMessage = "Please enter a complete 6-digit room code."
            )
            return
        }
        _actionState.value = LobbyActionState(isBusy = true, errorMessage = null)
        viewModelScope.launch {
            val result = repository.joinRoom(clean)
            result.fold(
                onSuccess = { room ->
                    _actionState.value = LobbyActionState(isBusy = false)
                    onJoined(room.roomCode)
                },
                onFailure = { err ->
                    _actionState.value = LobbyActionState(
                        isBusy = false,
                        errorMessage = err.localizedMessage ?: "Could not join room $clean."
                    )
                }
            )
        }
    }

    fun deleteRoom(roomCode: String) {
        viewModelScope.launch {
            val result = repository.deleteRoom(roomCode)
            result.onFailure { err ->
                _actionState.value = _actionState.value.copy(
                    errorMessage = err.localizedMessage ?: "Failed to delete room."
                )
            }
        }
    }
}
