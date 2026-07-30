package com.example.apnipost.features.home.presentation

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.net.toFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.apnipost.core.session.manager.SessionManager
import com.example.apnipost.features.auth.data.remote.toUserSession
import com.example.apnipost.features.auth.data.repository.AuthException
import com.example.apnipost.features.auth.data.repository.AuthRepository
import com.example.apnipost.features.home.data.cache.HomeMemoryCache
import com.example.apnipost.features.home.data.model.Category
import com.example.apnipost.features.home.data.model.Post
import com.example.apnipost.features.home.data.repository.CategoriesRepository
import com.example.apnipost.features.home.data.repository.PostsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

const val AllCategoryName = "All"

private const val HOME_POSTS_TAG = "ApniPost/HomePosts"

data class HomeUiState(
    val isUploadingPhoto: Boolean = false,
    val photoUploadError: String? = null,
    val categories: List<Category> = emptyList(),
    val isLoadingCategories: Boolean = true,
    val categoriesError: String? = null,
    val isLoadingPosts: Boolean = true,
    val postsError: String? = null,
)

/**
 * Pure presentation ViewModel for Home.
 *
 * Seeds from [HomeMemoryCache] when startup data is present and skips the cold
 * network fetch. [loadCategories]/[loadPosts] remain for pull-to-refresh /
 * manual refresh and non-Splash entry (e.g. post-login).
 */
class HomeViewModel(
    private val appContext: Context,
    private val sessionManager: SessionManager,
    private val repository: AuthRepository = AuthRepository(),
    private val categoriesRepository: CategoriesRepository = CategoriesRepository(),
    private val postsRepository: PostsRepository = PostsRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _categories = MutableStateFlow<List<Category>>(emptyList())
    val categories: StateFlow<List<Category>> = _categories.asStateFlow()

    private val _allPosts = MutableStateFlow<List<Post>>(emptyList())
    val allPosts: StateFlow<List<Post>> = _allPosts.asStateFlow()

    private val _selectedCategory = MutableStateFlow(AllCategoryName)
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _filteredPosts = MutableStateFlow<List<Post>>(emptyList())
    val filteredPosts: StateFlow<List<Post>> = _filteredPosts.asStateFlow()

    private var activeUploadJob: Job? = null

    init {
        seedFromCache()
        if (!HomeMemoryCache.hasStartupData()) {
            loadCategories()
            loadPosts()
        }
    }

    private fun seedFromCache() {
        categoriesRepository.cachedCategories()?.let { cached ->
            _categories.value = cached
            _uiState.update {
                it.copy(
                    categories = cached,
                    isLoadingCategories = false,
                )
            }
        }
        postsRepository.cachedPosts()?.let { cached ->
            _allPosts.value = cached
            recomputeFilteredPosts()
            _uiState.update {
                it.copy(isLoadingPosts = false)
            }
        }
    }

    fun loadCategories() {
        viewModelScope.launch {
            val hasCachedCategories = categoriesRepository.cachedCategories() != null
            _uiState.update {
                it.copy(
                    isLoadingCategories = !hasCachedCategories,
                    categoriesError = null,
                )
            }
            categoriesRepository.fetchCategories()
                .onSuccess { list ->
                    _categories.value = list
                    _uiState.update {
                        it.copy(
                            categories = list,
                            isLoadingCategories = false,
                            categoriesError = null,
                        )
                    }
                }
                .onFailure { error ->
                    if (hasCachedCategories || _categories.value.isNotEmpty()) {
                        _uiState.update {
                            it.copy(isLoadingCategories = false)
                        }
                    } else {
                        _categories.value = emptyList()
                        _uiState.update {
                            it.copy(
                                categories = emptyList(),
                                isLoadingCategories = false,
                                categoriesError = error.message
                                    ?: "Could not load categories. Please try again.",
                            )
                        }
                    }
                }
        }
    }

    fun loadPosts() {
        viewModelScope.launch {
            val hasCachedPosts = postsRepository.cachedPosts() != null
            Log.d(
                HOME_POSTS_TAG,
                "loadPosts: start selectedCategory=${_selectedCategory.value} " +
                    "hasCachedPosts=$hasCachedPosts",
            )
            _uiState.update {
                it.copy(
                    isLoadingPosts = !hasCachedPosts,
                    postsError = null,
                )
            }
            postsRepository.fetchPosts()
                .onSuccess { list ->
                    _allPosts.value = list
                    recomputeFilteredPosts()
                    Log.d(
                        HOME_POSTS_TAG,
                        "loadPosts: SUCCESS allPosts=${_allPosts.value.size} " +
                            "filteredPosts=${_filteredPosts.value.size} " +
                            "selectedCategory=${_selectedCategory.value}",
                    )
                    _uiState.update {
                        it.copy(
                            isLoadingPosts = false,
                            postsError = null,
                        )
                    }
                }
                .onFailure { error ->
                    Log.e(
                        HOME_POSTS_TAG,
                        "loadPosts: FAILURE ${error::class.java.simpleName}: ${error.message}",
                        error,
                    )
                    if (hasCachedPosts || _allPosts.value.isNotEmpty()) {
                        _uiState.update {
                            it.copy(isLoadingPosts = false)
                        }
                    } else {
                        _allPosts.value = emptyList()
                        recomputeFilteredPosts()
                        _uiState.update {
                            it.copy(
                                isLoadingPosts = false,
                                postsError = error.message
                                    ?: "Could not load posts. Please try again.",
                            )
                        }
                    }
                    Log.d(
                        HOME_POSTS_TAG,
                        "loadPosts: after failure allPosts=${_allPosts.value.size} " +
                            "filteredPosts=${_filteredPosts.value.size} " +
                            "selectedCategory=${_selectedCategory.value}",
                    )
                }
        }
    }

    fun selectCategory(categoryName: String) {
        _selectedCategory.value = categoryName
        recomputeFilteredPosts()
        Log.d(
            HOME_POSTS_TAG,
            "selectCategory: selectedCategory=${_selectedCategory.value} " +
                "allPosts=${_allPosts.value.size} filteredPosts=${_filteredPosts.value.size}",
        )
    }

    fun consumeCategoriesError() {
        _uiState.update { it.copy(categoriesError = null) }
    }

    fun consumePostsError() {
        _uiState.update { it.copy(postsError = null) }
    }

    private fun recomputeFilteredPosts() {
        val selected = _selectedCategory.value
        val posts = _allPosts.value
        _filteredPosts.value = if (selected == AllCategoryName) {
            posts
        } else {
            posts.filter { it.category == selected }
        }
        Log.d(
            HOME_POSTS_TAG,
            "recomputeFilteredPosts: selectedCategory=$selected " +
                "allPosts=${posts.size} filteredPosts=${_filteredPosts.value.size}",
        )
    }

    fun uploadPhoto(uri: Uri) {
        activeUploadJob?.cancel()
        activeUploadJob = viewModelScope.launch {
            _uiState.update { it.copy(isUploadingPhoto = true, photoUploadError = null) }
            try {
                val session = sessionManager.currentSession()
                val phone = session?.phone.orEmpty()
                val name = session?.name.orEmpty()
                if (phone.isBlank()) {
                    _uiState.update {
                        it.copy(photoUploadError = "Missing phone number.")
                    }
                    return@launch
                }

                val jpegBytes = withContext(Dispatchers.IO) { readUriBytes(uri) }
                if (jpegBytes == null || jpegBytes.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            photoUploadError = "Could not read the selected image. Please try again.",
                        )
                    }
                    return@launch
                }

                val uploadedUrl = repository.uploadProfilePhoto(phone = phone, jpegBytes = jpegBytes)
                    .getOrElse { error ->
                        _uiState.update {
                            it.copy(photoUploadError = error.toUserMessage())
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
                        _uiState.update { it.copy(photoUploadError = null) }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(photoUploadError = error.toUserMessage())
                        }
                    }
            } finally {
                _uiState.update { it.copy(isUploadingPhoto = false) }
                activeUploadJob = null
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
        private val categoriesRepository: CategoriesRepository = CategoriesRepository(),
        private val postsRepository: PostsRepository = PostsRepository(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                return HomeViewModel(
                    appContext = appContext.applicationContext,
                    sessionManager = sessionManager,
                    repository = repository,
                    categoriesRepository = categoriesRepository,
                    postsRepository = postsRepository,
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }
}
