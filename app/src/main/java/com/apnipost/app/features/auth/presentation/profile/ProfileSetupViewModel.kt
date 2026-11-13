package com.apnipost.app.features.auth.presentation.profile

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.net.toFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apnipost.app.R
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.features.auth.data.remote.AuthUserDto
import com.apnipost.app.features.auth.data.remote.toUserSession
import com.apnipost.app.features.auth.data.repository.AuthException
import com.apnipost.app.features.auth.data.repository.AuthRepository
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProfileSetupUiState(
    val phoneNumber: String = "",
    val name: String = "",
    val photoUri: Uri? = null,
    /** Shown only after Continue is pressed with an empty/whitespace name. */
    val showNameError: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String = "",
    /** One-shot: navigate after create-profile (or recovery) succeeds. */
    val isSuccess: Boolean = false,
) {
    val isContinueEnabled: Boolean
        get() = name.any { !it.isWhitespace() } && !isLoading
}

class ProfileSetupViewModel(
    phoneNumber: String,
    private val appContext: Context,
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
                it.copy(
                    errorMessage = appContext.getString(R.string.error_missing_phone_go_back),
                )
            }
            return
        }

        val selectedPhotoUri = _uiState.value.photoUri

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

            // Never send content:// to create-profile. Backend stores a URL or null.
            // upload-profile-photo requires an existing user row, so create first with null photo.
            val createResult = repository.createProfile(
                phone = phone,
                name = trimmed,
                profilePhoto = null,
            )

            createResult
                .onSuccess { createdUser ->
                    finishAfterCreate(
                        phone = phone,
                        name = trimmed,
                        createdUser = createdUser,
                        selectedPhotoUri = selectedPhotoUri,
                    )
                }
                .onFailure { error ->
                    if (error.isUserAlreadyExists()) {
                        Log.w(TAG, "create-profile already exists; recovering via complete-login")
                        recoverExistingUser(
                            phone = phone,
                            name = trimmed,
                            selectedPhotoUri = selectedPhotoUri,
                        )
                    } else {
                        Log.e(
                            TAG,
                            "create-profile failed code=${(error as? AuthException)?.code} msg=${error.message}",
                        )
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
    }

    fun consumeSuccess() {
        _uiState.update { it.copy(isSuccess = false) }
    }

    private suspend fun finishAfterCreate(
        phone: String,
        name: String,
        createdUser: AuthUserDto,
        selectedPhotoUri: Uri?,
    ) {
        if (selectedPhotoUri == null) {
            sessionManager.saveSession(createdUser.toUserSession())
            markSuccess()
            return
        }

        val photoUrl = uploadSelectedPhoto(phone, selectedPhotoUri)
        if (photoUrl == null) {
            // Stay on Profile Setup; do not navigate or pretend the photo saved.
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isSuccess = false,
                    errorMessage = it.errorMessage.ifBlank {
                        appContext.getString(R.string.error_could_not_upload_photo)
                    },
                )
            }
            return
        }

        repository.updateProfile(phone = phone, name = name, profilePhoto = photoUrl)
            .onSuccess { updated ->
                sessionManager.saveSession(updated.toUserSession())
                markSuccess()
            }
            .onFailure { error ->
                Log.e(TAG, "update-profile after upload failed: ${error.message}")
                // Upload already succeeded — persist URL locally so Home/Profile show it.
                sessionManager.saveSession(
                    createdUser.copy(profile_photo = photoUrl).toUserSession(),
                )
                markSuccess()
            }
    }

    private suspend fun recoverExistingUser(
        phone: String,
        name: String,
        selectedPhotoUri: Uri?,
    ) {
        val loginResult = repository.completeLogin(phone)
        val existing = loginResult.getOrNull()?.user
        if (existing == null) {
            val err = loginResult.exceptionOrNull()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isSuccess = false,
                    errorMessage = err.toUserMessage(),
                )
            }
            return
        }

        var profilePhotoUrl: String? = null
        if (selectedPhotoUri != null) {
            profilePhotoUrl = uploadSelectedPhoto(phone, selectedPhotoUri)
            if (profilePhotoUrl == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isSuccess = false,
                        errorMessage = it.errorMessage.ifBlank {
                            appContext.getString(R.string.error_could_not_upload_photo)
                        },
                    )
                }
                return
            }
        }

        repository.updateProfile(
            phone = phone,
            name = name,
            profilePhoto = profilePhotoUrl,
        )
            .onSuccess { updated ->
                sessionManager.saveSession(updated.toUserSession())
                markSuccess()
            }
            .onFailure { error ->
                Log.e(TAG, "recovery update-profile failed: ${error.message}")
                if (profilePhotoUrl != null) {
                    sessionManager.saveSession(
                        existing.copy(profile_photo = profilePhotoUrl).toUserSession(),
                    )
                    markSuccess()
                } else {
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

    /**
     * Same as Edit Profile after shared crop/optimize: local URI → JPEG bytes →
     * upload-profile-photo → public URL.
     */
    private suspend fun uploadSelectedPhoto(phone: String, selectedUri: Uri): String? {
        val jpegBytes = withContext(Dispatchers.IO) { readUriBytes(selectedUri) }
        if (jpegBytes == null || jpegBytes.isEmpty()) {
            _uiState.update {
                it.copy(
                    errorMessage = appContext.getString(R.string.error_could_not_read_image),
                )
            }
            Log.e(TAG, "Failed to read selected photo for upload")
            return null
        }

        return repository.uploadProfilePhoto(phone = phone, jpegBytes = jpegBytes)
            .onFailure { error ->
                Log.e(TAG, "upload-profile-photo failed: ${error.message}")
                _uiState.update {
                    it.copy(errorMessage = error.toUserMessage())
                }
            }
            .getOrNull()
    }

    private fun markSuccess() {
        _uiState.update {
            it.copy(
                isLoading = false,
                isSuccess = true,
                errorMessage = "",
            )
        }
    }

    /** Same read strategy as EditProfileViewModel for local/cache URIs. */
    private fun readUriBytes(uri: Uri): ByteArray? {
        try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.isNotEmpty()) return bytes
            }
        } catch (_: Exception) {
            // Fall through to file-path strategies.
        }

        val file = resolveLocalFile(uri) ?: return null
        if (!file.exists() || !file.canRead()) return null
        return try {
            FileInputStream(file).use { it.readBytes() }
        } catch (_: Exception) {
            try {
                file.readBytes()
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun resolveLocalFile(uri: Uri): File? {
        return try {
            when {
                uri.scheme.equals("file", ignoreCase = true) -> {
                    runCatching { uri.toFile() }.getOrNull()
                        ?: uri.path?.let { path -> File(Uri.decode(path)) }
                }
                uri.scheme == null && !uri.path.isNullOrBlank() -> {
                    File(Uri.decode(uri.path!!))
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun Throwable?.toUserMessage(): String {
        return (this as? AuthException)?.message
            ?: this?.message
            ?: appContext.getString(R.string.error_generic)
    }

    private fun Throwable.isUserAlreadyExists(): Boolean {
        val message = (this as? AuthException)?.message.orEmpty().lowercase()
        val code = (this as? AuthException)?.code.orEmpty()
        return code == "BAD_REQUEST" && message.contains("already exists")
    }

    class Factory(
        private val phoneNumber: String,
        private val sessionManager: SessionManager,
        private val appContext: Context,
        private val repository: AuthRepository = AuthRepository(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ProfileSetupViewModel::class.java)) {
                return ProfileSetupViewModel(
                    phoneNumber = phoneNumber,
                    appContext = appContext.applicationContext,
                    repository = repository,
                    sessionManager = sessionManager,
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }

    companion object {
        const val NAME_MAX_LENGTH = 100
        private const val TAG = "ProfileSetupVM"
    }
}
