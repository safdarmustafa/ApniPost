package com.example.apnipost.features.auth.presentation.profile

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

data class ProfileSetupUiState(
    val phoneNumber: String = "",
    val name: String = "",
    val photoUri: Uri? = null,
    /** Shown only after Continue is pressed with an empty/whitespace name. */
    val showNameError: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String = "",
    /** One-shot: navigate to Home after create-profile succeeds. */
    val isSuccess: Boolean = false,
) {
    val isContinueEnabled: Boolean
        get() = name.any { !it.isWhitespace() } && !isLoading
}

class ProfileSetupViewModel(
    phoneNumber: String,
    private val repository: AuthRepository = AuthRepository(),
    private val sessionManager: SessionManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileSetupUiState(phoneNumber = phoneNumber))
    val uiState: StateFlow<ProfileSetupUiState> = _uiState.asStateFlow()

    fun onNameChange(value: String) {
        _uiState.update {
            it.copy(
                name = value.take(NAME_MAX_LENGTH),
                showNameError = false,
                errorMessage = "",
            )
        }
    }

    fun onPhotoSelected(uri: Uri?) {
        _uiState.update { it.copy(photoUri = uri, errorMessage = "") }
    }

    fun onContinue() {
        val trimmed = _uiState.value.name.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    showNameError = true,
                    isSuccess = false,
                )
            }
            return
        }

        val phone = _uiState.value.phoneNumber
        if (phone.isBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Missing phone number. Go back and try again.")
            }
            return
        }

        val profilePhoto = _uiState.value.photoUri?.toString()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    name = trimmed,
                    showNameError = false,
                    isLoading = true,
                    errorMessage = "",
                    isSuccess = false,
                )
            }

            repository.createProfile(
                phone = phone,
                name = trimmed,
                profilePhoto = profilePhoto,
            )
                .onSuccess { user ->
                    val sessionToSave = user.toUserSession()
                    com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                        "1_BEFORE_SAVE (create-profile)",
                        sessionToSave.profilePhoto,
                        "id=${sessionToSave.id} name='${sessionToSave.name}' inputPhotoUri='${_uiState.value.photoUri}'",
                    )
                    sessionManager.saveSession(sessionToSave)
                    val roundTrip = sessionManager.currentSession()
                    com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                        "2_AFTER_DATASTORE_READ (create-profile)",
                        roundTrip?.profilePhoto,
                        "id=${roundTrip?.id} name='${roundTrip?.name}' isNull=${roundTrip == null}",
                    )
                    _uiState.update {
                        it.copy(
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
        private val phoneNumber: String,
        private val sessionManager: SessionManager,
        private val repository: AuthRepository = AuthRepository(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ProfileSetupViewModel::class.java)) {
                return ProfileSetupViewModel(
                    phoneNumber = phoneNumber,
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
