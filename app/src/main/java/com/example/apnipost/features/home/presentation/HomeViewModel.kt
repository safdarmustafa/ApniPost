package com.example.apnipost.features.home.presentation

import android.content.Context
import android.net.Uri
import androidx.core.net.toFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.apnipost.core.session.manager.SessionManager
import com.example.apnipost.features.auth.data.remote.toUserSession
import com.example.apnipost.features.auth.data.repository.AuthException
import com.example.apnipost.features.auth.data.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

data class HomeUiState(
    val isUploadingPhoto: Boolean = false,
    val photoUploadError: String? = null,
)

/**
 * Home photo upload: crop/optimize URI → R2 via upload-profile-photo → update-profile → session.
 */
class HomeViewModel(
    private val appContext: Context,
    private val sessionManager: SessionManager,
    private val repository: AuthRepository = AuthRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun uploadPhoto(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingPhoto = true, photoUploadError = null) }

            val session = sessionManager.currentSession()
            val phone = session?.phone.orEmpty()
            val name = session?.name.orEmpty()
            if (phone.isBlank()) {
                _uiState.update {
                    it.copy(
                        isUploadingPhoto = false,
                        photoUploadError = "Missing phone number.",
                    )
                }
                return@launch
            }

            val jpegBytes = withContext(Dispatchers.IO) { readUriBytes(uri) }
            if (jpegBytes == null || jpegBytes.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isUploadingPhoto = false,
                        photoUploadError = "Could not read the selected image. Please try again.",
                    )
                }
                return@launch
            }

            val uploadedUrl = repository.uploadProfilePhoto(phone = phone, jpegBytes = jpegBytes)
                .getOrElse { error ->
                    _uiState.update {
                        it.copy(
                            isUploadingPhoto = false,
                            photoUploadError = error.toUserMessage(),
                        )
                    }
                    return@launch
                }

            repository.updateProfile(
                phone = phone,
                name = name.ifBlank { "User" },
                profilePhoto = uploadedUrl,
            )
                .onSuccess { user ->
                    sessionManager.saveSession(user.toUserSession())
                    _uiState.update {
                        it.copy(isUploadingPhoto = false, photoUploadError = null)
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isUploadingPhoto = false,
                            photoUploadError = error.toUserMessage(),
                        )
                    }
                }
        }
    }

    fun consumePhotoUploadError() {
        _uiState.update { it.copy(photoUploadError = null) }
    }

    private fun readUriBytes(uri: Uri): ByteArray? {
        try {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.isNotEmpty()) return bytes
            }
        } catch (_: Exception) {
            // Fall through.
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
            ?: "Something went wrong. Please try again."
    }

    class Factory(
        private val appContext: Context,
        private val sessionManager: SessionManager,
        private val repository: AuthRepository = AuthRepository(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                return HomeViewModel(
                    appContext = appContext.applicationContext,
                    sessionManager = sessionManager,
                    repository = repository,
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }
}
