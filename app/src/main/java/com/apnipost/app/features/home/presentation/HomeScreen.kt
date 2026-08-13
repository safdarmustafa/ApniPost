package com.apnipost.app.features.home.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.apnipost.app.R
import com.apnipost.app.core.analytics.AnalyticsConstants
import com.apnipost.app.core.analytics.AnalyticsEvent
import com.apnipost.app.core.analytics.AnalyticsManager
import com.apnipost.app.core.image.rememberImageSelectionLauncher
import com.apnipost.app.core.image.rememberProfilePhotoModel
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.features.editor.presentation.saveBitmapToMediaStore
import com.apnipost.app.features.home.data.model.Category
import com.apnipost.app.features.home.data.model.MediaType
import com.apnipost.app.features.home.data.model.Post
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Same threshold as Home feed video autoplay (≥50% visible ⇒ actively viewed). */
private const val PostViewedVisibilityFraction = 0.5f
private val CategoryChipSpacing = 8.dp
private val CategoryChipHeight = 32.dp
private const val HomeExportLogTag = "ApniPostExport"
private val ChipSelectionAnimMillis = 180
private val CategoryChipShape = RoundedCornerShape(percent = 50)
private val MoreSheetTopCorner = 28.dp

// Deep Blue + White branding (same values as Subscription / Profile screens)
private val HomeDeepBlue = Color(0xFF0B1F4D)
private val HomeAccentBlue = Color(0xFF2F80ED)
private val HomeAccentBlueSoft = Color(0xFF2F80ED).copy(alpha = 0.12f)
private val HomeSurface = Color.White
private val HomeOnSurface = Color(0xFF0F172B)
private val HomeOnSurfaceMuted = Color(0xFF64748B)
/** Official WhatsApp brand green — Share button only. */
private val HomeWhatsAppGreen = Color(0xFF25D366)

/**
 * Home is the only working screen (Crafto-style).
 * Change photo opens a bottom sheet; there is no editor page/overlay/navigation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onProfileClick: () -> Unit = {},
    /** Restored session display name from [SessionManager]. */
    sessionDisplayName: String = "",
    /** Restored session profile photo URI string from [SessionManager]. */
    sessionProfilePhotoUri: Uri? = null,
    /** Upload cropped photo to R2 + update-profile via [HomeViewModel]. */
    onProfilePhotoSelected: (Uri) -> Unit = {},
    isUploadingPhoto: Boolean = false,
    photoUploadError: String? = null,
    onPhotoUploadErrorConsumed: () -> Unit = {},
    /** Independent from posts — never blocks Home chrome. */
    isCategoriesLoading: Boolean = false,
    categories: List<Category> = emptyList(),
    categoriesError: String? = null,
    onCategoriesErrorConsumed: () -> Unit = {},
    /** Independent from categories — only drives the posts container. */
    isPostsLoading: Boolean = false,
    filteredPosts: List<Post> = emptyList(),
    selectedCategory: String = AllCategoryName,
    onCategorySelected: (String) -> Unit = {},
    /** Called on Home UI ON_RESUME (skip handled in ViewModel for first resume after init). */
    onHomeResumed: () -> Unit = {},
    /** Called when Home leaves composition (e.g. Profile); not Activity background alone. */
    onHomeLeftComposition: () -> Unit = {},
    postsError: String? = null,
    onPostsErrorConsumed: () -> Unit = {},
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onHomeResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onHomeLeftComposition()
        }
    }

    // UI-only chip — not stored in Supabase.
    val homeCategories = remember(categories) {
        listOf(LocalAllCategory) + categories
            .filter { it.showOnHome }
            .sortedBy { it.displayOrder }
    }
    val moreCategories = remember(categories) {
        categories
            .filter { !it.showOnHome }
            .sortedBy { it.displayOrder }
    }
    LaunchedEffect(categories, selectedCategory) {
        if (selectedCategory == AllCategoryName) return@LaunchedEffect
        if (categories.none { it.name == selectedCategory }) {
            onCategorySelected(AllCategoryName)
        }
    }
    val selectedCategoryModel = remember(selectedCategory, categories) {
        if (selectedCategory == AllCategoryName) {
            LocalAllCategory
        } else {
            categories.find { it.name == selectedCategory }
        }
    }
    var showPhotoSheet by rememberSaveable { mutableStateOf(false) }
    var showMoreSheet by rememberSaveable { mutableStateOf(false) }
    var selectedUserPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val photoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val moreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Revert optimistic local preview and show a Snackbar on upload failure.
    LaunchedEffect(photoUploadError) {
        val message = photoUploadError?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        selectedUserPhotoUri = null
        snackbarHostState.showSnackbar(message)
        onPhotoUploadErrorConsumed()
    }

    LaunchedEffect(categoriesError) {
        val message = categoriesError?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onCategoriesErrorConsumed()
    }

    LaunchedEffect(postsError) {
        val message = postsError?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onPostsErrorConsumed()
    }

    val resolvedDisplayName = sessionDisplayName
        .ifBlank { stringResource(R.string.auth_your_name) }
    val remoteProfilePhotoModel: Any = rememberProfilePhotoModel(
        sessionProfilePhotoUri ?: R.drawable.profile_dummy,
    )
    val isSessionPhotoRemote = remember(sessionProfilePhotoUri) {
        val scheme = sessionProfilePhotoUri?.scheme?.lowercase()
        scheme == "http" || scheme == "https"
    }
    // The local preview stays on screen until Coil has actually decoded the
    // uploaded URL, so the avatar never falls back to a pending network load.
    val onRemoteProfilePhotoLoaded: () -> Unit = {
        if (isSessionPhotoRemote) {
            selectedUserPhotoUri = null
        }
    }

    // Full-screen upload overlay only — never on the TopBar avatar.
    var isAwaitingPhotoUploadResult by remember { mutableStateOf(false) }
    LaunchedEffect(isUploadingPhoto, photoUploadError) {
        if (isAwaitingPhotoUploadResult && !isUploadingPhoto) {
            isAwaitingPhotoUploadResult = false
            if (photoUploadError.isNullOrBlank()) {
                snackbarHostState.showSnackbar("Profile photo updated")
            }
        }
    }
    val showPhotoUploadOverlay = isAwaitingPhotoUploadResult || isUploadingPhoto

    val imagePickerCrop = rememberImageSelectionLauncher(
        onImageReady = { readyUri ->
            selectedUserPhotoUri = readyUri
            showPhotoSheet = false
            isAwaitingPhotoUploadResult = true
            onProfilePhotoSelected(readyUri)
        },
        onPickerDismissedWithoutSelection = {
            showPhotoSheet = false
        },
    )

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        showPhotoSheet = false
        val capturedUri = pendingCameraUri
        pendingCameraUri = null
        if (success && capturedUri != null) {
            imagePickerCrop.startCrop(capturedUri)
        }
    }

    fun launchCameraCapture() {
        val photoFile = File(context.cacheDir, "camera_capture_${System.currentTimeMillis()}.jpg")
        val photoUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile,
        )
        pendingCameraUri = photoUri
        cameraCaptureLauncher.launch(photoUri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            showPhotoSheet = false
        }
    }

    fun onTakePhotoClick() {
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCameraPermission) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun downloadPost(post: Post, geometry: PostTemplateGeometry?) {
        if (geometry == null) {
            Toast.makeText(
                context,
                context.getString(R.string.home_download_failed),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val measuredGeometry = geometry
        scope.launch {
            val mediaType = post.mediaType.trim().lowercase()
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val profileModel: Any = selectedUserPhotoUri
                        ?: sessionProfilePhotoUri
                        ?: R.drawable.profile_dummy
                    when (mediaType) {
                        MediaType.VIDEO, MediaType.GIF -> {
                            val profileKey = VisibleBrandedExportCache.profileKey(
                                localPhotoUri = selectedUserPhotoUri,
                                sessionProfilePhotoUri = sessionProfilePhotoUri,
                            )
                            VisibleBrandedExportCache.pin(post.id)
                            try {
                                val exported = VisibleBrandedExportCache.getOrExport(
                                    context = context,
                                    post = post,
                                    profileImageModel = profileModel,
                                    displayName = resolvedDisplayName,
                                    profileKey = profileKey,
                                    geometry = measuredGeometry,
                                )
                                saveExportedMp4ToGallery(
                                    context = context,
                                    sourceFile = exported,
                                    displayName = "ApniPost_${post.id}_${System.currentTimeMillis()}",
                                )
                            } finally {
                                VisibleBrandedExportCache.unpin(post.id)
                            }
                        }
                        else -> {
                            val bitmap = renderPostTemplateBitmap(
                                context = context,
                                templateImageUrl = post.mediaUrl,
                                profileImageModel = profileModel,
                                displayName = resolvedDisplayName,
                                geometry = measuredGeometry,
                            )
                            saveBitmapToMediaStore(
                                context = context,
                                bitmap = bitmap,
                                displayName = "ApniPost_${post.id}_${System.currentTimeMillis()}",
                            )
                            bitmap.recycle()
                        }
                    }
                }.onFailure { error ->
                    Log.e(HomeExportLogTag, "Download export failed for post=${post.id}", error)
                }.isSuccess
            }
            val message = if (success) {
                when (mediaType) {
                    MediaType.VIDEO -> context.getString(R.string.home_download_success_video)
                    MediaType.GIF -> context.getString(R.string.home_download_success_gif)
                    else -> context.getString(R.string.home_download_success_image)
                }
            } else {
                context.getString(R.string.home_download_failed)
            }
            if (success) {
                AnalyticsManager.track(
                    AnalyticsEvent.DownloadSuccess(mediaType = mediaType),
                )
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun sharePostToWhatsApp(post: Post, geometry: PostTemplateGeometry?) {
        val whatsappInstalled = runCatching {
            context.packageManager.getPackageInfo("com.whatsapp", 0)
            true
        }.getOrDefault(false)

        if (!whatsappInstalled) {
            Toast.makeText(
                context,
                context.getString(R.string.home_whatsapp_not_installed),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }

        if (geometry == null) {
            Toast.makeText(
                context,
                context.getString(R.string.home_download_failed),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val measuredGeometry = geometry

        val mediaType = post.mediaType.trim().lowercase()
        scope.launch {
            val sharePayload = withContext(Dispatchers.IO) {
                runCatching {
                    val profileModel: Any = selectedUserPhotoUri
                        ?: sessionProfilePhotoUri
                        ?: R.drawable.profile_dummy
                    when (mediaType) {
                        MediaType.VIDEO, MediaType.GIF -> {
                            val profileKey = VisibleBrandedExportCache.profileKey(
                                localPhotoUri = selectedUserPhotoUri,
                                sessionProfilePhotoUri = sessionProfilePhotoUri,
                            )
                            VisibleBrandedExportCache.pin(post.id)
                            try {
                                val exported = VisibleBrandedExportCache.getOrExport(
                                    context = context,
                                    post = post,
                                    profileImageModel = profileModel,
                                    displayName = resolvedDisplayName,
                                    profileKey = profileKey,
                                    geometry = measuredGeometry,
                                )
                                // Reuse branded cache file directly — no extra copy.
                                // Delayed unpin keeps the file readable for WhatsApp.
                                VisibleBrandedExportCache.unpinLater(post.id)
                                fileProviderUriForMp4(context, exported)
                            } catch (t: Throwable) {
                                VisibleBrandedExportCache.unpin(post.id)
                                throw t
                            }
                        }
                        else -> {
                            val bitmap = renderPostTemplateBitmap(
                                context = context,
                                templateImageUrl = post.mediaUrl,
                                profileImageModel = profileModel,
                                displayName = resolvedDisplayName,
                                geometry = measuredGeometry,
                            )
                            val file = File(context.cacheDir, "whatsapp_share_${post.id}.png")
                            FileOutputStream(file).use { stream ->
                                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                            }
                            bitmap.recycle()
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file,
                            )
                            uri to "image/png"
                        }
                    }
                }.onFailure { error ->
                    Log.e(HomeExportLogTag, "WhatsApp export failed for post=${post.id}", error)
                }.getOrNull()
            }

            if (sharePayload == null) {
                Toast.makeText(
                    context,
                    context.getString(R.string.home_download_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }

            val (shareUri, mimeType) = sharePayload
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = if (mimeType.startsWith("video/")) "video/*" else mimeType
                putExtra(Intent.EXTRA_STREAM, shareUri)
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(intent)
            }.onSuccess {
                AnalyticsManager.track(
                    AnalyticsEvent.ShareSuccess(
                        mediaType = mediaType,
                        platform = AnalyticsConstants.Platform.WHATSAPP,
                    ),
                )
            }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.home_whatsapp_not_installed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = HomeSurface,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            HomeTopBar(
                localPhotoUri = selectedUserPhotoUri,
                remotePhotoModel = remoteProfilePhotoModel,
                onRemotePhotoLoaded = onRemoteProfilePhotoLoaded,
                onProfileClick = onProfileClick,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // isCategoriesLoading is intentionally unused for blocking —
            // "All" is local; remote chips append as categories arrive.
            CategorySection(
                categories = homeCategories,
                selectedCategory = selectedCategoryModel,
                onCategoryClick = { onCategorySelected(it.name) },
                onMoreClick = { showMoreSheet = true },
                modifier = Modifier.fillMaxWidth(),
            )

            PostSection(
                isPostsLoading = isPostsLoading,
                filteredPosts = filteredPosts,
                selectedCategory = selectedCategory,
                localPhotoUri = selectedUserPhotoUri,
                sessionProfilePhotoUri = sessionProfilePhotoUri,
                remoteProfilePhotoModel = remoteProfilePhotoModel,
                onRemoteProfilePhotoLoaded = onRemoteProfilePhotoLoaded,
                displayName = resolvedDisplayName,
                changePhotoEnabled = !isUploadingPhoto,
                onWhatsappShareClick = { post, geometry -> sharePostToWhatsApp(post, geometry) },
                onDownloadClick = { post, geometry -> downloadPost(post, geometry) },
                onChangeYourPhotoClick = {
                    if (!isUploadingPhoto) showPhotoSheet = true
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }

    if (showPhotoUploadOverlay) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(enabled = true, onClick = {}),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color.White)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Uploading profile photo...",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    if (showPhotoSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPhotoSheet = false },
            sheetState = photoSheetState,
            containerColor = HomeSurface,
        ) {
            ChangePhotoBottomSheetContent(
                onTakePhotoClick = { onTakePhotoClick() },
                onChooseFromLibraryClick = {
                    imagePickerCrop.launchGallery()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
            )
        }
    }

    if (showMoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreSheet = false },
            sheetState = moreSheetState,
            containerColor = HomeSurface,
            shape = RoundedCornerShape(
                topStart = MoreSheetTopCorner,
                topEnd = MoreSheetTopCorner,
            ),
            dragHandle = { BottomSheetDefaults.DragHandle() },
        ) {
            MoreCategoriesBottomSheetContent(
                categories = moreCategories,
                selectedCategory = selectedCategoryModel,
                onCategoryClick = { category ->
                    onCategorySelected(category.name)
                    showMoreSheet = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(top = 8.dp, bottom = 32.dp),
            )
        }
    }
}

@Composable
private fun ChangePhotoBottomSheetContent(
    onTakePhotoClick: () -> Unit,
    onChooseFromLibraryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.home_change_your_photo),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = HomeOnSurface,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        TextButton(
            onClick = onTakePhotoClick,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = HomeAccentBlue),
        ) {
            Text(
                text = stringResource(R.string.home_take_photo),
                modifier = Modifier.fillMaxWidth(),
                fontWeight = FontWeight.Medium,
            )
        }
        TextButton(
            onClick = onChooseFromLibraryClick,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(contentColor = HomeAccentBlue),
        ) {
            Text(
                text = stringResource(R.string.home_choose_from_library),
                modifier = Modifier.fillMaxWidth(),
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoreCategoriesBottomSheetContent(
    categories: List<Category>,
    selectedCategory: Category?,
    onCategoryClick: (Category) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "More Categories",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = HomeDeepBlue,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CategoryChipSpacing),
            verticalArrangement = Arrangement.spacedBy(CategoryChipSpacing),
        ) {
            categories.forEach { category ->
                HomeCategoryChip(
                    label = category.name,
                    selected = category.id == selectedCategory?.id,
                    onClick = { onCategoryClick(category) },
                )
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    localPhotoUri: Uri?,
    remotePhotoModel: Any,
    onRemotePhotoLoaded: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        color = HomeSurface,
        tonalElevation = 1.dp,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                color = HomeDeepBlue,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(HomeAccentBlueSoft)
                    .border(1.5.dp, HomeAccentBlue.copy(alpha = 0.35f), CircleShape)
                    .clickable(onClick = onProfileClick),
                contentAlignment = Alignment.Center,
            ) {
                ProfileAvatar(
                    localPhotoUri = localPhotoUri,
                    remotePhotoModel = remotePhotoModel,
                    onRemotePhotoLoaded = onRemotePhotoLoaded,
                    contentDescription = stringResource(R.string.home_profile_content_description),
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape),
                )
            }
        }
    }
}

@Composable
private fun CategorySection(
    categories: List<Category>,
    selectedCategory: Category?,
    onCategoryClick: (Category) -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMoreSelected = selectedCategory != null && !selectedCategory.showOnHome
    LazyRow(
        modifier = modifier.padding(vertical = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(CategoryChipSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(
            items = categories,
            key = { it.id },
        ) { category ->
            HomeCategoryChip(
                label = category.name,
                selected = category.id == selectedCategory?.id,
                onClick = { onCategoryClick(category) },
            )
        }
        item(key = "more") {
            HomeCategoryChip(
                label = "More",
                selected = isMoreSelected,
                onClick = onMoreClick,
                showDropdownArrow = true,
            )
        }
    }
}

@Composable
private fun PostSection(
    isPostsLoading: Boolean,
    filteredPosts: List<Post>,
    selectedCategory: String,
    localPhotoUri: Uri?,
    sessionProfilePhotoUri: Uri?,
    remoteProfilePhotoModel: Any,
    onRemoteProfilePhotoLoaded: () -> Unit,
    displayName: String,
    changePhotoEnabled: Boolean,
    onWhatsappShareClick: (Post, PostTemplateGeometry?) -> Unit,
    onDownloadClick: (Post, PostTemplateGeometry?) -> Unit,
    onChangeYourPhotoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showLoadingCard = isPostsLoading && filteredPosts.isEmpty()
    val showEmpty = !isPostsLoading && filteredPosts.isEmpty()
    val showPosts = filteredPosts.isNotEmpty()

    BoxWithConstraints(modifier = modifier) {
        // One complete post fills the LazyColumn viewport (below categories).
        val postViewportHeight = maxHeight

        AnimatedVisibility(
            visible = showLoadingCard,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            PostsLoadingCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(postViewportHeight)
                    .padding(horizontal = 16.dp),
            )
        }

        AnimatedVisibility(
            visible = showPosts,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            val listState = rememberLazyListState()
            val snapFlingBehavior = rememberSnapFlingBehavior(
                lazyListState = listState,
            )
            // Reset to first post only on intentional category entry — never on
            // silent background refresh / soft catalog updates.
            LaunchedEffect(selectedCategory) {
                listState.scrollToItem(0)
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollable(
                        state = listState,
                        orientation = Orientation.Vertical,
                        flingBehavior = snapFlingBehavior,
                    ),
                state = listState,
                flingBehavior = snapFlingBehavior,
                userScrollEnabled = true,
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                itemsIndexed(
                    items = filteredPosts,
                    key = { _, post -> post.id },
                ) { index, post ->
                    val retainPostIds = buildSet {
                        add(post.id)
                        filteredPosts.getOrNull(index - 1)?.id?.let { add(it) }
                        filteredPosts.getOrNull(index + 1)?.id?.let { add(it) }
                    }
                    PostFeedItem(
                        post = post,
                        nextPostForExport = filteredPosts.getOrNull(index + 1),
                        localPhotoUri = localPhotoUri,
                        sessionProfilePhotoUri = sessionProfilePhotoUri,
                        remoteProfilePhotoModel = remoteProfilePhotoModel,
                        onRemoteProfilePhotoLoaded = onRemoteProfilePhotoLoaded,
                        displayName = displayName,
                        changePhotoEnabled = changePhotoEnabled,
                        retainExportPostIds = retainPostIds,
                        onWhatsappShareClick = { geometry -> onWhatsappShareClick(post, geometry) },
                        onDownloadClick = { geometry -> onDownloadClick(post, geometry) },
                        onChangeYourPhotoClick = onChangeYourPhotoClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillParentMaxHeight(),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showEmpty,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No templates found",
                    style = MaterialTheme.typography.bodyLarge,
                    color = HomeOnSurfaceMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun PostsLoadingCard(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HomeAccentBlueSoft),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(40.dp),
                color = HomeAccentBlue,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Loading posts...",
                style = MaterialTheme.typography.bodyMedium,
                color = HomeOnSurfaceMuted,
            )
        }
    }
}

@Composable
private fun HomeCategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDropdownArrow: Boolean = false,
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.03f else 1f,
        animationSpec = tween(durationMillis = ChipSelectionAnimMillis),
        label = "homeCategoryChipScale",
    )
    FilterChip(
        selected = selected,
        onClick = onClick,
        shape = CategoryChipShape,
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = HomeDeepBlue.copy(alpha = 0.25f),
            selectedBorderColor = Color.Transparent,
            borderWidth = 1.dp,
            selectedBorderWidth = 0.dp,
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = HomeSurface,
            labelColor = HomeDeepBlue,
            iconColor = HomeDeepBlue,
            selectedContainerColor = HomeAccentBlue,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White,
            selectedTrailingIconColor = Color.White,
        ),
        label = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showDropdownArrow) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        },
        modifier = modifier
            .height(CategoryChipHeight)
            .defaultMinSize(minHeight = CategoryChipHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    )
}

@Composable
private fun PostFeedItem(
    post: Post,
    localPhotoUri: Uri?,
    sessionProfilePhotoUri: Uri?,
    remoteProfilePhotoModel: Any,
    onRemoteProfilePhotoLoaded: () -> Unit,
    displayName: String,
    onWhatsappShareClick: (PostTemplateGeometry?) -> Unit,
    onDownloadClick: (PostTemplateGeometry?) -> Unit,
    onChangeYourPhotoClick: () -> Unit,
    changePhotoEnabled: Boolean = true,
    retainExportPostIds: Set<String> = emptySet(),
    nextPostForExport: Post? = null,
    modifier: Modifier = Modifier,
) {
    // Geometry measured by the on-screen card; Download/Share replay it so the
    // exported image matches this preview exactly.
    var templateGeometry by remember { mutableStateOf<PostTemplateGeometry?>(null) }
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isActivelyViewed by remember(post.id) { mutableStateOf(false) }
    var trackedCurrentView by remember(post.id) { mutableStateOf(false) }
    var isLifecycleStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    val profileModel: Any = localPhotoUri
        ?: sessionProfilePhotoUri
        ?: R.drawable.profile_dummy
    val profileKey = VisibleBrandedExportCache.profileKey(
        localPhotoUri = localPhotoUri,
        sessionProfilePhotoUri = sessionProfilePhotoUri,
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isLifecycleStarted = true
                Lifecycle.Event.ON_STOP -> isLifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Fire once per continuous ≥50% visibility window (same gate as video autoplay).
    LaunchedEffect(post.id, isActivelyViewed, isLifecycleStarted) {
        if (!isActivelyViewed) {
            trackedCurrentView = false
            return@LaunchedEffect
        }
        if (!isLifecycleStarted || trackedCurrentView) return@LaunchedEffect
        trackedCurrentView = true
        AnalyticsManager.track(
            AnalyticsEvent.PostViewed(
                postId = post.id,
                category = post.category,
                mediaType = post.mediaType.trim().lowercase(),
            ),
        )
    }

    // Prefetch branded export for the visible video/GIF once geometry is ready.
    LaunchedEffect(
        post.id,
        post.mediaUrl,
        post.mediaType,
        nextPostForExport?.id,
        displayName,
        profileKey,
        templateGeometry,
        retainExportPostIds,
    ) {
        val geometry = templateGeometry ?: return@LaunchedEffect
        val retainIds = retainExportPostIds.ifEmpty { setOf(post.id) }
        val mediaType = post.mediaType.trim().lowercase()
        if (mediaType == MediaType.VIDEO || mediaType == MediaType.GIF) {
            VisibleBrandedExportCache.prefetch(
                context = context,
                post = post,
                profileImageModel = profileModel,
                displayName = displayName,
                profileKey = profileKey,
                geometry = geometry,
                retainPostIds = retainIds,
            )
        }
        val next = nextPostForExport
        if (next != null) {
            val nextType = next.mediaType.trim().lowercase()
            if (nextType == MediaType.VIDEO || nextType == MediaType.GIF) {
                VisibleBrandedExportCache.prefetch(
                    context = context,
                    post = next,
                    profileImageModel = profileModel,
                    displayName = displayName,
                    profileKey = profileKey,
                    geometry = geometry,
                    retainPostIds = retainIds,
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                if (!coordinates.isAttached) {
                    isActivelyViewed = false
                    return@onGloballyPositioned
                }
                val bounds = coordinates.boundsInWindow()
                val viewHeight = view.height.toFloat()
                if (bounds.height <= 0f || bounds.width <= 0f || viewHeight <= 0f) {
                    isActivelyViewed = false
                    return@onGloballyPositioned
                }
                val visibleHeight =
                    min(bounds.bottom, viewHeight) - max(bounds.top, 0f)
                val fraction = (visibleHeight / bounds.height).coerceIn(0f, 1f)
                isActivelyViewed = fraction >= PostViewedVisibilityFraction
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Media fills remaining viewport above actions so one post occupies the screen.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            PostTemplateCard(
                templateImageUrl = post.mediaUrl,
                mediaType = post.mediaType,
                localPhotoUri = localPhotoUri,
                remoteProfilePhotoModel = remoteProfilePhotoModel,
                onRemoteProfilePhotoLoaded = onRemoteProfilePhotoLoaded,
                displayName = displayName,
                onGeometryMeasured = { templateGeometry = it },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onWhatsappShareClick(templateGeometry) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HomeWhatsAppGreen,
                        contentColor = Color.White,
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 4.dp,
                        focusedElevation = 2.dp,
                        hoveredElevation = 3.dp,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.home_whatsapp_share),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = { onDownloadClick(templateGeometry) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HomeAccentBlue,
                        contentColor = Color.White,
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 4.dp,
                        focusedElevation = 2.dp,
                        hoveredElevation = 3.dp,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.home_download),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Button(
                onClick = onChangeYourPhotoClick,
                enabled = changePhotoEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HomeDeepBlue,
                    contentColor = Color.White,
                    disabledContainerColor = HomeDeepBlue.copy(alpha = 0.4f),
                    disabledContentColor = Color.White.copy(alpha = 0.8f),
                ),
            ) {
                Text(
                    text = stringResource(R.string.home_change_your_photo),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun MediaTypeBadge(
    type: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = Color.Black.copy(alpha = 0.65f),
    ) {
        Text(
            text = type.uppercase(),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** Local UI-only "All" chip; never fetched from Supabase. */
private val LocalAllCategory = Category(
    id = "local_all",
    name = AllCategoryName,
    displayOrder = Int.MIN_VALUE,
    showOnHome = true,
)

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun HomeScreenPreview() {
    ApniPostTheme {
        HomeScreen()
    }
}
