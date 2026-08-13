package com.apnipost.app.features.home.presentation

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apnipost.app.core.session.manager.SessionManager
import com.apnipost.app.features.auth.data.remote.toUserSession
import com.apnipost.app.features.auth.data.repository.AuthException
import com.apnipost.app.features.auth.data.repository.AuthRepository
import com.apnipost.app.features.home.data.cache.HomeMemoryCache
import com.apnipost.app.features.home.data.model.Category
import com.apnipost.app.features.home.data.model.Post
import com.apnipost.app.features.home.data.repository.CategoriesRepository
import com.apnipost.app.features.home.data.repository.PostsRepository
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
private const val AUDIT_TAG = "APNIPOST-AUDIT"

/** In-memory freshness window: resume/category avoid hammering Supabase. */
private const val POSTS_REFRESH_STALE_AFTER_MS = 60_000L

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
 * Seeds from [HomeMemoryCache] when startup data is present for instant first paint,
 * then always runs [loadPosts] so the full Supabase catalog replaces any startup subset.
 * Successful refreshes shuffle into [_allPosts] but soft-update [filteredPosts] so the
 * currently visible feed is not stolen; hard sync happens on intentional category entry
 * or when Home leaves composition and returns (e.g. Profile → Home).
 * [loadCategories] still runs only when startup did not already supply categories.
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

    /** Authoritative shuffled catalog used for filtering on intentional transitions. */
    private val _allPosts = MutableStateFlow<List<Post>>(emptyList())
    val allPosts: StateFlow<List<Post>> = _allPosts.asStateFlow()

    private val _selectedCategory = MutableStateFlow(AllCategoryName)
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _filteredPosts = MutableStateFlow<List<Post>>(emptyList())
    val filteredPosts: StateFlow<List<Post>> = _filteredPosts.asStateFlow()

    private var activeUploadJob: Job? = null
    /** Single in-flight full posts refresh; newer requests cancel older ones. */
    private var postsRefreshJob: Job? = null
    private var postsRefreshGeneration: Int = 0
    /**
     * HomeScreen's first ON_RESUME is dispatched when the lifecycle observer is
     * attached (already RESUMED). Skip that so init's loadPosts() is not doubled.
     */
    private var skipNextHomeResumeRefresh: Boolean = true
    /**
     * Set when Home leaves composition (navigated away). Next resume hard-syncs
     * the visible filter to the latest shuffled catalog. Background→foreground
     * does not dispose composition, so it will not hard-sync.
     */
    private var hardSyncFilteredOnNextResume: Boolean = false
    /** ElapsedRealtime of last successful full posts refresh. */
    private var lastSuccessfulPostsRefreshElapsedMs: Long = 0L
    /**
     * Last displayed first-post id per category (including [AllCategoryName]).
     * In-memory only; used to avoid repeating the same lead item after a full refresh.
     */
    private val previousFirstPostIdByCategory = mutableMapOf<String, String>()

    init {
        seedFromCache()
        val hasStartupData = HomeMemoryCache.hasStartupData()
        val cachedCount = HomeMemoryCache.posts?.size ?: -1
        Log.d(AUDIT_TAG, "cacheHasStartupData=$hasStartupData")
        Log.d(AUDIT_TAG, "cachedPostsCount=$cachedCount")
        logCategoryDistribution("initCached", HomeMemoryCache.posts.orEmpty())
        if (!hasStartupData) {
            loadCategories()
        }
        // Always full-refresh posts: startup cache is interim only, never final.
        loadPosts()
    }

    /**
     * Called when Home leaves the composition tree (e.g. navigate to Profile).
     * Not called for Activity background while Home remains composed.
     */
    fun onHomeLeftComposition() {
        hardSyncFilteredOnNextResume = true
    }

    /**
     * Called when Home's UI lifecycle reaches ON_RESUME (foreground return or
     * back from Profile). Skips the synthetic first resume after ViewModel init.
     * Hard-syncs filtered feed only after composition leave; otherwise silent stale refresh.
     */
    fun onHomeResumed() {
        if (skipNextHomeResumeRefresh) {
            skipNextHomeResumeRefresh = false
            return
        }
        if (hardSyncFilteredOnNextResume) {
            hardSyncFilteredOnNextResume = false
            // Safe transition: user left Home; apply latest shuffled catalog to the feed.
            recomputeFilteredPosts()
        }
        loadPostsIfStale()
    }

    /** Resume/category path: refresh only when content is considered stale. */
    private fun loadPostsIfStale() {
        val hasDisplay = _allPosts.value.isNotEmpty() || _filteredPosts.value.isNotEmpty()
        if (hasDisplay && lastSuccessfulPostsRefreshElapsedMs > 0L) {
            val age = SystemClock.elapsedRealtime() - lastSuccessfulPostsRefreshElapsedMs
            if (age < POSTS_REFRESH_STALE_AFTER_MS) {
                Log.d(
                    HOME_POSTS_TAG,
                    "loadPostsIfStale: skip fresh ageMs=$age staleAfterMs=$POSTS_REFRESH_STALE_AFTER_MS",
                )
                return
            }
        }
        loadPosts()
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
        postsRefreshJob?.cancel()
        val generation = ++postsRefreshGeneration
        postsRefreshJob = viewModelScope.launch {
            val hasCachedPosts = postsRepository.cachedPosts() != null ||
                _allPosts.value.isNotEmpty() ||
                _filteredPosts.value.isNotEmpty()
            Log.d(
                HOME_POSTS_TAG,
                "loadPosts: start selectedCategory=${_selectedCategory.value} " +
                    "hasCachedPosts=$hasCachedPosts generation=$generation",
            )
            _uiState.update {
                it.copy(
                    isLoadingPosts = !hasCachedPosts,
                    postsError = null,
                )
            }
            postsRepository.fetchPosts()
                .onSuccess { list ->
                    if (generation != postsRefreshGeneration) return@onSuccess
                    // Shuffle into catalog memory; soft-publish so the viewport is not stolen.
                    val shuffled = shuffleFullCatalogWithAntiRepeat(list)
                    _allPosts.value = shuffled
                    publishFilteredAfterCatalogRefresh()
                    lastSuccessfulPostsRefreshElapsedMs = SystemClock.elapsedRealtime()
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
                    if (generation != postsRefreshGeneration) return@onFailure
                    Log.e(
                        HOME_POSTS_TAG,
                        "loadPosts: FAILURE ${error::class.java.simpleName}: ${error.message}",
                        error,
                    )
                    if (hasCachedPosts || _allPosts.value.isNotEmpty() ||
                        _filteredPosts.value.isNotEmpty()
                    ) {
                        // Keep existing posts visible on refresh failure.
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
        if (categoryName == _selectedCategory.value) return
        val before = _allPosts.value
        Log.d(AUDIT_TAG, "selectedCategory=$categoryName")
        Log.d(AUDIT_TAG, "postsBeforeFilter=${before.size}")
        logCategoryDistribution("beforeFilter", before)
        _selectedCategory.value = categoryName
        // Intentional category entry: hard filter from latest shuffled catalog.
        recomputeFilteredPosts()
        Log.d(AUDIT_TAG, "postsAfterFilter=${_filteredPosts.value.size}")
        Log.d(
            HOME_POSTS_TAG,
            "selectCategory: selectedCategory=${_selectedCategory.value} " +
                "allPosts=${_allPosts.value.size} filteredPosts=${_filteredPosts.value.size}",
        )
        // Silent refresh only when stale; must not cause a second visible rebuild.
        loadPostsIfStale()
    }

    /** Temporary diagnostic — remove after runtime proof. Category names/counts only. */
    private fun logCategoryDistribution(label: String, posts: List<Post>) {
        val counts = posts.groupingBy { it.category }.eachCount().toSortedMap()
        if (counts.isEmpty()) {
            Log.d(AUDIT_TAG, "$label category=(none) count=0")
            return
        }
        counts.forEach { (category, count) ->
            Log.d(AUDIT_TAG, "$label category=$category count=$count")
        }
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

    /**
     * After a silent catalog refresh: if nothing is on screen yet, publish the new
     * order; otherwise preserve the current filtered order (and append newly arrived
     * posts for this category) so the viewport is not stolen.
     */
    private fun publishFilteredAfterCatalogRefresh() {
        if (_filteredPosts.value.isEmpty()) {
            recomputeFilteredPosts()
            return
        }
        softUpdateFilteredPreservingOrder()
    }

    /**
     * Keeps the user's current category feed order stable while adopting post objects
     * from the latest [_allPosts] catalog. New matching posts are appended at the end.
     */
    private fun softUpdateFilteredPreservingOrder() {
        val selected = _selectedCategory.value
        val catalog = _allPosts.value
        val byId = catalog.associateBy { it.id }
        val previous = _filteredPosts.value
        val kept = previous.mapNotNull { byId[it.id] }.filter { post ->
            selected == AllCategoryName || post.category == selected
        }
        val keptIds = kept.mapTo(mutableSetOf()) { it.id }
        val extras = catalog.filter { post ->
            post.id !in keptIds &&
                (selected == AllCategoryName || post.category == selected)
        }
        _filteredPosts.value = kept + extras
        Log.d(
            HOME_POSTS_TAG,
            "softUpdateFilteredPreservingOrder: selectedCategory=$selected " +
                "kept=${kept.size} extras=${extras.size} " +
                "filteredPosts=${_filteredPosts.value.size}",
        )
    }

    /**
     * Shuffles a successful full-catalog fetch and avoids repeating the previous
     * first item for [AllCategoryName] and each named category when alternatives exist.
     * Startup subset / failed fetches never call this.
     */
    private fun shuffleFullCatalogWithAntiRepeat(posts: List<Post>): List<Post> {
        if (posts.isEmpty()) return posts
        if (posts.size == 1) {
            val only = posts[0]
            previousFirstPostIdByCategory[AllCategoryName] = only.id
            previousFirstPostIdByCategory[only.category] = only.id
            return posts
        }

        val result = posts.toMutableList().also { it.shuffle() }

        // All feed: avoid same global first when possible.
        avoidSameFirstAtIndex(
            list = result,
            firstIndex = 0,
            previousId = previousFirstPostIdByCategory[AllCategoryName],
            candidateIndices = result.indices.toList(),
        )

        // Each category: avoid same first occurrence when that category has >1 posts.
        val categories = result.map { it.category }.distinct()
        for (category in categories) {
            val indices = result.indices.filter { result[it].category == category }
            if (indices.size <= 1) continue
            avoidSameFirstAtIndex(
                list = result,
                firstIndex = indices.first(),
                previousId = previousFirstPostIdByCategory[category],
                candidateIndices = indices,
            )
        }

        previousFirstPostIdByCategory[AllCategoryName] = result.first().id
        for (category in result.map { it.category }.distinct()) {
            previousFirstPostIdByCategory[category] =
                result.first { it.category == category }.id
        }
        return result
    }

    /**
     * If [list][firstIndex] matches [previousId], swap with another index from
     * [candidateIndices] whose post id differs (when one exists).
     */
    private fun avoidSameFirstAtIndex(
        list: MutableList<Post>,
        firstIndex: Int,
        previousId: String?,
        candidateIndices: List<Int>,
    ) {
        if (previousId == null || candidateIndices.size <= 1) return
        if (list[firstIndex].id != previousId) return
        val altIndex = candidateIndices.firstOrNull { list[it].id != previousId } ?: return
        if (altIndex == firstIndex) return
        val tmp = list[firstIndex]
        list[firstIndex] = list[altIndex]
        list[altIndex] = tmp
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
