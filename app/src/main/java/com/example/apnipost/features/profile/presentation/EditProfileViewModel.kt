package com.example.apnipost.features.profile.presentation

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.apnipost.core.session.manager.SessionManager
import com.example.apnipost.features.auth.data.remote.toUserSession
import com.example.apnipost.features.auth.data.repository.AuthException
import com.example.apnipost.features.auth.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditProfileUiState(
    val name: String = "",
    val photoUri: Uri? = null,
    val isLoading: Boolean = false,
    /** Shown after Save is pressed with an empty/whitespace name. */
    val showNameError: Boolean = false,
    val errorMessage: String = "",
    /** One-shot: navigate back to Profile after update-profile succeeds. */
    val isSuccess: Boolean = false,
) {
    val isSaveEnabled: Boolean
        get() = name.any { !it.isWhitespace() } && !isLoading
}

/**
 * Edit Profile: validates name, calls update-profile, refreshes local session.
 * Phone is read only from [SessionManager.currentSession] — never from UI input.
 * Photo upload is not implemented in this phase.
 */
class EditProfileViewModel(
    initialName: String,
    initialPhotoUri: Uri? = null,
    private val repository: AuthRepository = AuthRepository(),
    private val sessionManager: SessionManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        EditProfileUiState(
            name = initialName.take(NAME_MAX_LENGTH),
            photoUri = initialPhotoUri,
        ),
    )
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    fun onNameChange(value: String) {
        _uiState.update {
            it.copy(
                name = value.take(NAME_MAX_LENGTH),
                showNameError = false,
                errorMessage = "",
                isSuccess = false,
            )
        }
    }

    fun onPhotoSelected(uri: Uri?) {
        if (uri == null) return
        _uiState.update {
            it.copy(photoUri = uri, errorMessage = "", isSuccess = false)
        }
    }

    fun onSave() {
        val trimmed = _uiState.value.name.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(showNameError = true, isLoading = false, isSuccess = false)
            }
            return
        }

        viewModelScope.launch {
            val phone = sessionManager.currentSession()?.phone.orEmpty()
            if (phone.isBlank()) {
                _uiState.update {
                    it.copy(
                        errorMessage = "Missing phone number.",
                        isLoading = false,
                        isSuccess = false,
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    name = trimmed,
                    showNameError = false,
                    isLoading = true,
                    errorMessage = "",
                    isSuccess = false,
                )
            }

            repository.updateProfile(phone = phone, name = trimmed)
                .onSuccess { user ->
                    sessionManager.saveSession(user.toUserSession())
                    _uiState.update {
                        it.copy(
                            name = user.name.orEmpty().ifBlank { trimmed },
                            isLoading = false,
                            isSuccess = true,
                            errorMessage = "",
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = false,
                            errorMessage = error.toUserMessage(),
                        )
                    }
                }
        }
    }

    fun consumeSuccess() {
        _uiState.update { it.copy(isSuccess = false) }
    }

    private fun Throwable.toUserMessage(): String {
        return (this as? AuthException)?.message
            ?: message
            ?: "Something went wrong. Please try again."
    }

    class Factory(
        private val initialName: String,
        private val initialPhotoUri: Uri? = null,
        private val sessionManager: SessionManager,
        private val repository: AuthRepository = AuthRepository(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(EditProfileViewModel::class.java)) {
                return EditProfileViewModel(
                    initialName = initialName,
                    initialPhotoUri = initialPhotoUri,
                    repository = repository,
                    sessionManager = sessionManager,
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }

    companion object {
        const val NAME_MAX_LENGTH = 100
    }
}
