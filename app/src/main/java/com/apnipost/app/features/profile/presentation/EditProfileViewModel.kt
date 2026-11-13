package com.apnipost.app.features.profile.presentation

import android.content.Context
import android.net.Uri
import androidx.core.net.toFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apnipost.app.R
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.features.auth.data.remote.toUserSession
import com.apnipost.app.features.auth.data.repository.AuthException
import com.apnipost.app.features.auth.data.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

data class EditProfileUiState(
    val name: String = "",
    /** Name when the screen opened — used to detect name-only edits. */
    val originalName: String = "",
    val photoUri: Uri? = null,
    /**
     * Local cropped/optimized image pending upload.
     * Kept in UI state so it survives until Save (single source of truth).
     */
    val pendingUploadImageUri: Uri? = null,
    val isLoading: Boolean = false,
    /** Shown after Save is pressed with an empty/whitespace name. */
    val showNameError: Boolean = false,
    val errorMessage: String = "",
    /** One-shot: navigate back to Profile after update-profile succeeds. */
    val isSuccess: Boolean = false,
    /**
     * True when name changed and/or a new photo is pending.
     * Always visible in UI; this only controls enabled vs disabled.
     */
    val isSaveEnabled: Boolean = false,
)

private fun EditProfileUiState.recomputeSaveEnabled(): EditProfileUiState {
    val trimmedName = name.trim()
    val enabled = !isLoading &&
        (trimmedName != originalName || pendingUploadImageUri != null)
    return if (isSaveEnabled == enabled) this else copy(isSaveEnabled = enabled)
}

/**
 * Edit Profile: validates name, optionally uploads JPEG, then calls update-profile with URL.
 * Phone is read only from [SessionManager.currentSession] — never from UI input.
 */
class EditProfileViewModel(
    initialName: String,
    initialPhotoUri: Uri? = null,
    private val appContext: Context,
    private val repository: AuthRepository = AuthRepository(),
    private val sessionManager: SessionManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        EditProfileUiState(
            name = initialName.take(NAME_MAX_LENGTH),
            originalName = initialName.take(NAME_MAX_LENGTH).trim(),
            photoUri = initialPhotoUri,
            pendingUploadImageUri = null,
        ).recomputeSaveEnabled(),
    )
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    init {
        // AppNavHost may create this ViewModel before sessionFlow emits; always
        // hydrate name + https profile photo from SessionManager.
        viewModelScope.launch {
            hydrateFromSession()
        }
    }

    private suspend fun hydrateFromSession() {
        val session = sessionManager.currentSession() ?: return
        val sessionName = session.name.take(NAME_MAX_LENGTH)
        val sessionPhotoUri = session.profilePhoto
            ?.takeIf { it.isNotBlank() }
            ?.let { url -> toSessionPhotoUri(url, session.lastSyncedAt) }

        _uiState.update { state ->
            // Never overwrite a newly selected local photo.
            if (state.pendingUploadImageUri != null) {
                return@update state.recomputeSaveEnabled()
            }
            state.copy(
                name = if (state.name.isBlank()) sessionName else state.name,
                // Baseline for dirty-check must be the real session name.
                originalName = sessionName.trim(),
                photoUri = state.photoUri ?: sessionPhotoUri,
            ).recomputeSaveEnabled()
        }
    }

    private fun toSessionPhotoUri(profilePhoto: String, lastSyncedAt: Long): Uri? {
        val display = if (profilePhoto.startsWith("http", ignoreCase = true)) {
            val separator = if (profilePhoto.contains("?")) "&" else "?"
            "$profilePhoto${separator}t=$lastSyncedAt"
        } else {
            profilePhoto
        }
        return runCatching { Uri.parse(display) }.getOrNull()
    }

    fun onNameChange(value: String) {
        _uiState.update {
            it.copy(
                name = value.take(NAME_MAX_LENGTH),
                showNameError = false,
                errorMessage = "",
                isSuccess = false,
            ).recomputeSaveEnabled()
        }
    }

    fun onPhotoSelected(uri: Uri?) {
        if (uri == null) return
        _uiState.update {
            it.copy(
                photoUri = uri,
                pendingUploadImageUri = uri,
                errorMessage = "",
                isSuccess = false,
            ).recomputeSaveEnabled()
        }
    }

    fun onSave() {
        val state = _uiState.value
        val trimmed = state.name.trim()
        // Photo-only save still requires a non-empty current name (unchanged is fine).
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(showNameError = true, isLoading = false, isSuccess = false)
                    .recomputeSaveEnabled()
            }
            return
        }

        viewModelScope.launch {
            val phone = sessionManager.currentSession()?.phone.orEmpty()
            if (phone.isBlank()) {
                _uiState.update {
                    it.copy(
                        errorMessage = appContext.getString(R.string.error_missing_phone),
                        isLoading = false,
                        isSuccess = false,
                    ).recomputeSaveEnabled()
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
                ).recomputeSaveEnabled()
            }

            val selectedUri = _uiState.value.pendingUploadImageUri
            var profilePhotoUrl: String? = null

            if (selectedUri != null) {
                val jpegBytes = withContext(Dispatchers.IO) { readUriBytes(selectedUri) }
                if (jpegBytes == null || jpegBytes.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = false,
                            errorMessage = appContext.getString(R.string.error_could_not_read_image),
                        ).recomputeSaveEnabled()
                    }
                    return@launch
                }

                val uploadResult = repository.uploadProfilePhoto(phone = phone, jpegBytes = jpegBytes)
                val uploadedUrl = uploadResult.getOrElse { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = false,
                            errorMessage = error.toUserMessage(),
                        ).recomputeSaveEnabled()
                    }
                    return@launch
                }
                profilePhotoUrl = uploadedUrl
            }

            // Always send current name (unchanged is OK). Photo URL only if uploaded.
            repository.updateProfile(
                phone = phone,
                name = trimmed,
                profilePhoto = profilePhotoUrl,
            )
                .onSuccess { user ->
                    sessionManager.saveSession(user.toUserSession())
                    val remotePhoto = user.profile_photo
                        ?.takeIf { it.isNotBlank() }
                        ?.let { url ->
                            val bust = System.currentTimeMillis()
                            val separator = if (url.contains("?")) "&" else "?"
                            runCatching { Uri.parse("$url${separator}t=$bust") }.getOrNull()
                        }
                    _uiState.update {
                        it.copy(
                            name = user.name.orEmpty().ifBlank { trimmed },
                            originalName = user.name.orEmpty().ifBlank { trimmed }.trim(),
                            photoUri = remotePhoto ?: it.photoUri,
                            pendingUploadImageUri = null,
                            isLoading = false,
                            isSuccess = true,
                            errorMessage = "",
                        ).recomputeSaveEnabled()
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = false,
                            errorMessage = error.toUserMessage(),
                        ).recomputeSaveEnabled()
                    }
                }
        }
    }

    fun consumeSuccess() {
        _uiState.update { it.copy(isSuccess = false) }
    }

    /**
     * Reads local crop/optimize cache files reliably.
     * Tries ContentResolver, then file-scheme File / FileInputStream fallbacks.
     */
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

    private fun Throwable.toUserMessage(): String {
        return (this as? AuthException)?.message
            ?: message
            ?: appContext.getString(R.string.error_generic)
    }

    class Factory(
        private val initialName: String,
        private val initialPhotoUri: Uri? = null,
        private val appContext: Context,
        private val sessionManager: SessionManager,
        private val repository: AuthRepository = AuthRepository(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(EditProfileViewModel::class.java)) {
                return EditProfileViewModel(
                    initialName = initialName,
                    initialPhotoUri = initialPhotoUri,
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
    }
}
