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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandCircleDown
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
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
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Same threshold as Home feed video autoplay (≥50% visible ⇒ actively viewed). */
private const val PostViewedVisibilityFraction = 0.5f
private val CategoryChipSpacing = 8.dp

/** Category chips wrap onto this many rows; the rest move into the More sheet. */
private const val CategoryMaxLines = 2
private val CategoryChipHeight = 32.dp
private const val HomeExportLogTag = "ApniPostExport"
private const val GeometryWaitTimeoutMs = 1_500L

/** Pages kept composed on each side of the current post (preloads next/previous). */
private const val FeedBeyondViewportPageCount = 1

/** How long a post must stay on screen before its background export starts. */
private const val BackgroundExportSettleMs = 1_500L

/** Fraction of a page a slow drag must cover before release moves to the next post. */
private const val FeedPageSnapThreshold = 0.3f
private val ActionButtonIconSize = 22.dp
private val ActionButtonHeight = 64.dp
private val ActionButtonCorner = 14.dp
private val ActionButtonSpacing = 10.dp
private val ActionButtonBorderWidth = 1.5.dp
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
private val HomeShareGreenBrush = Brush.verticalGradient(
    listOf(Color(0xFF4CBB47), Color(0xFF2E9634)),
)
private val HomeActionNeutralBorder = Color(0xFFC5CBD6)
private val HomeNewBadgeOrange = Color(0xFFE8590C)

/**
 * Home is the only working screen (Crafto-style).
 * Change photo opens a bottom sheet; there is no editor page/overlay/navigation.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onProfileClick: () -> Unit = {},
    onRingtonesClick: () -> Unit = {},
    /** Orange dot on the Ringtones button until the user opens it once. */
    showRingtonesNewBadge: Boolean = false,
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
    // Home chips that did not fit the two category rows; shown first in More.
    var overflowHomeCategories by remember { mutableStateOf(emptyList<Category>()) }
    var selectedUserPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val photoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val moreSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // One Share/Download at a time: repeated taps would stack full exports in memory.
    var activeExport by remember { mutableStateOf<HomeExportState?>(null) }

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
        if (activeExport != null) return
        if (geometry == null) {
            Toast.makeText(
                context,
                context.getString(R.string.home_download_failed),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val measuredGeometry = geometry
        activeExport = HomeExportState(post.id, HomeExportAction.Download)
        scope.launch {
            try {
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
                                        userInitiated = true,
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
            } finally {
                activeExport = null
            }
        }
    }

    fun sharePostToWhatsApp(post: Post, geometry: PostTemplateGeometry?) {
        if (activeExport != null) return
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
        activeExport = HomeExportState(post.id, HomeExportAction.Share)
        scope.launch {
            try {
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
                                        userInitiated = true,
                                    )
                                    // WhatsApp reads the file after we return; share a
                                    // stable copy so cache trims can never pull it away.
                                    cacheExportedMp4ForShare(
                                        context = context,
                                        sourceFile = exported,
                                        fileBaseName = "whatsapp_share_${post.id}",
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
                                // JPEG encodes ~10x faster than PNG and is far smaller for WhatsApp.
                                val file = File(context.cacheDir, "whatsapp_share_${post.id}.jpg")
                                try {
                                    FileOutputStream(file).use { stream ->
                                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)) {
                                            error("Unable to compress share image")
                                        }
                                    }
                                } finally {
                                    bitmap.recycle()
                                }
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                uri to "image/jpeg"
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
            } finally {
                activeExport = null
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
                onRingtonesClick = onRingtonesClick,
                showRingtonesNewBadge = showRingtonesNewBadge,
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
                onMoreClick = { hidden ->
                    overflowHomeCategories = hidden
                    showMoreSheet = true
                },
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
                activeExport = activeExport,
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
                categories = overflowHomeCategories + moreCategories,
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
            text = stringResource(R.string.home_more_categories),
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
                    label = categoryDisplayName(category.name),
                    icon = categoryIcon(category.name),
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
    onRingtonesClick: () -> Unit,
    showRingtonesNewBadge: Boolean,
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
                // Same blue as the Download button.
                color = HomeAccentBlue,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RingtonesTopBarButton(
                    onClick = onRingtonesClick,
                    showNewBadge = showRingtonesNewBadge,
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
}

/**
 * Labelled pill (not a bare icon) so first-time users see what it opens.
 * [showNewBadge] adds a small orange dot until Ringtones has been opened once.
 */
@Composable
private fun RingtonesTopBarButton(
    onClick: () -> Unit,
    showNewBadge: Boolean,
) {
    Box {
        Row(
            modifier = Modifier
                .height(40.dp)
                .clip(CategoryChipShape)
                .background(HomeDeepBlue)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.home_ringtones_button),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        if (showNewBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(HomeSurface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(HomeNewBadgeOrange),
            )
        }
    }
}

/**
 * Category chips wrapped onto at most [CategoryMaxLines] rows, always ending in
 * the "More" chip. Home categories that do not fit are not dropped: they are
 * handed to [onMoreClick] and listed first in the More sheet.
 */
@Composable
private fun CategorySection(
    categories: List<Category>,
    selectedCategory: Category?,
    onCategoryClick: (Category) -> Unit,
    onMoreClick: (hiddenHomeCategories: List<Category>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var visibleCount by remember(categories) { mutableIntStateOf(categories.size) }
    val isMoreSelected = selectedCategory != null &&
        categories.take(visibleCount).none { it.id == selectedCategory.id }
    CategoryChipFlow(
        maxLines = CategoryMaxLines,
        onVisibleCountChanged = { visibleCount = it },
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        categories.forEach { category ->
            key(category.id) {
                HomeCategoryChip(
                    label = categoryDisplayName(category.name),
                    icon = categoryIcon(category.name),
                    fillWidth = true,
                    selected = category.id == selectedCategory?.id,
                    onClick = { onCategoryClick(category) },
                )
            }
        }
        HomeCategoryChip(
            label = stringResource(R.string.home_more),
            selected = isMoreSelected,
            onClick = { onMoreClick(categories.drop(visibleCount)) },
            showDropdownArrow = true,
            fillWidth = true,
        )
    }
}

/**
 * Flow layout for chips: the last child is the "More" chip and is always shown,
 * at the end of the last used row. Other children are placed in order until
 * [maxLines] rows are full; the rest are not placed, and their count is reported
 * through [onVisibleCountChanged].
 *
 * Rows that are full (the next chip did not fit) are justified: their chips
 * share the leftover width, so rows run edge to edge without reordering chips.
 */
@Composable
private fun CategoryChipFlow(
    maxLines: Int,
    onVisibleCountChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val gap = CategoryChipSpacing.roundToPx()
        val chipHeight = CategoryChipHeight.roundToPx()
        // Plan with natural widths first; each chip is then measured exactly once.
        val naturalWidths = measurables.map { it.maxIntrinsicWidth(chipHeight) }
        val moreIndex = measurables.lastIndex
        val moreWidth = naturalWidths[moreIndex]

        val rows = mutableListOf(mutableListOf<Int>())
        val fullRows = mutableSetOf<Int>()
        fun rowWidth(row: List<Int>) = row.sumOf { naturalWidths[it] } + gap * (row.size - 1).coerceAtLeast(0)
        fun reserveOn(line: Int) = if (line == maxLines - 1) gap + moreWidth else 0

        var hiddenAny = false
        for (index in 0 until moreIndex) {
            var row = rows.last()
            val start = if (row.isEmpty()) 0 else rowWidth(row) + gap
            if (start + naturalWidths[index] + reserveOn(rows.lastIndex) > maxWidth && row.isNotEmpty()) {
                fullRows += rows.lastIndex
                if (rows.size == maxLines) {
                    hiddenAny = true
                    break
                }
                row = mutableListOf()
                rows += row
            }
            if (row.isEmpty() && naturalWidths[index] + reserveOn(rows.lastIndex) > maxWidth &&
                rows.size == maxLines
            ) {
                hiddenAny = true
                break
            }
            row += index
        }
        val visibleCount = rows.sumOf { it.size }
        // "More" ends the last row, or opens a new one if there is still a free row.
        if (rows.last().isNotEmpty() &&
            rowWidth(rows.last()) + gap + moreWidth > maxWidth &&
            rows.size < maxLines
        ) {
            fullRows += rows.lastIndex
            rows += mutableListOf<Int>()
        }
        rows.last() += moreIndex
        if (hiddenAny) fullRows += rows.lastIndex
        onVisibleCountChanged(visibleCount)

        // Final widths: natural, plus an even share of the leftover in full rows.
        val finalWidths = naturalWidths.toMutableList()
        rows.forEachIndexed { line, row ->
            if (line !in fullRows || row.isEmpty()) return@forEachIndexed
            val extra = (maxWidth - rowWidth(row)).coerceAtLeast(0)
            val share = extra / row.size
            row.forEachIndexed { position, index ->
                finalWidths[index] += share + if (position == row.lastIndex) extra % row.size else 0
            }
        }

        val placeables = arrayOfNulls<Placeable>(measurables.size)
        rows.flatten().forEach { index ->
            placeables[index] = measurables[index].measure(
                Constraints(
                    minWidth = finalWidths[index].coerceAtMost(maxWidth),
                    maxWidth = finalWidths[index].coerceAtMost(maxWidth),
                ),
            )
        }
        val rowHeight = rows.flatten().maxOf { placeables[it]!!.height }

        layout(maxWidth, rows.size * rowHeight + (rows.size - 1) * gap) {
            rows.forEachIndexed { line, row ->
                var x = 0
                row.forEach { index ->
                    val placeable = placeables[index]!!
                    placeable.place(IntOffset(x, line * (rowHeight + gap)))
                    x += placeable.width + gap
                }
            }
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
    activeExport: HomeExportState?,
    onWhatsappShareClick: (Post, PostTemplateGeometry?) -> Unit,
    onDownloadClick: (Post, PostTemplateGeometry?) -> Unit,
    onChangeYourPhotoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showLoadingCard = isPostsLoading && filteredPosts.isEmpty()
    val showEmpty = !isPostsLoading && filteredPosts.isEmpty()
    val showPosts = filteredPosts.isNotEmpty()

    BoxWithConstraints(modifier = modifier) {
        // One complete post fills the pager viewport (below categories).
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
            // Reels-style feed: one post per page, and a swipe moves at most one
            // post no matter how fast it is. Only the current page and one on each
            // side are composed, so a fast flick never spins up a pile of players.
            val pagerState = rememberPagerState(pageCount = { filteredPosts.size })
            val exportProgress by VisibleBrandedExportCache.progress.collectAsState()
            val pagerFlingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(1),
                snapPositionalThreshold = FeedPageSnapThreshold,
            )
            // Reset to first post only on intentional category entry — never on
            // silent background refresh / soft catalog updates.
            LaunchedEffect(selectedCategory) {
                pagerState.scrollToPage(0)
            }
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = FeedBeyondViewportPageCount,
                flingBehavior = pagerFlingBehavior,
                userScrollEnabled = true,
                key = { index -> filteredPosts.getOrNull(index)?.id ?: index },
            ) { index ->
                val post = filteredPosts.getOrNull(index) ?: return@VerticalPager
                val exportingAction = activeExport?.takeIf { it.postId == post.id }?.action
                val retainPostIds = buildSet {
                    add(post.id)
                    filteredPosts.getOrNull(index - 1)?.id?.let { add(it) }
                    filteredPosts.getOrNull(index + 1)?.id?.let { add(it) }
                }
                PostFeedItem(
                    post = post,
                    localPhotoUri = localPhotoUri,
                    sessionProfilePhotoUri = sessionProfilePhotoUri,
                    remoteProfilePhotoModel = remoteProfilePhotoModel,
                    onRemoteProfilePhotoLoaded = onRemoteProfilePhotoLoaded,
                    displayName = displayName,
                    changePhotoEnabled = changePhotoEnabled,
                    retainExportPostIds = retainPostIds,
                    exportingAction = exportingAction,
                    // Only read while this post has a user-started export, so the
                    // background prefetch's progress ticks never recompose the feed.
                    exportProgress = exportingAction?.let { exportProgress[post.id] },
                    isSettledPage = pagerState.settledPage == index,
                    onWhatsappShareClick = { geometry -> onWhatsappShareClick(post, geometry) },
                    onDownloadClick = { geometry -> onDownloadClick(post, geometry) },
                    onChangeYourPhotoClick = onChangeYourPhotoClick,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                )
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
internal fun HomeCategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    showDropdownArrow: Boolean = false,
    fillWidth: Boolean = false,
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
            borderColor = HomeDeepBlue.copy(alpha = 0.35f),
            selectedBorderColor = Color.Transparent,
            borderWidth = 1.dp,
            selectedBorderWidth = 0.dp,
        ),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = HomeSurface,
            labelColor = HomeDeepBlue,
            iconColor = HomeDeepBlue,
            selectedContainerColor = HomeDeepBlue,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White,
            selectedTrailingIconColor = Color.White,
        ),
        label = {
            Row(
                // Justified chips fill the label slot so content stays centred
                // when the chip is stretched to its row width.
                modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (icon != null) {
                    Text(text = icon, fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showDropdownArrow) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Outlined.ExpandCircleDown,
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
    exportingAction: HomeExportAction? = null,
    exportProgress: Int? = null,
    isSettledPage: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // Geometry measured by the on-screen card; Download/Share replay it so the
    // exported image matches this preview exactly.
    var templateGeometry by remember { mutableStateOf<PostTemplateGeometry?>(null) }
    val itemScope = rememberCoroutineScope()
    // A tap that lands before the card's first layout waits briefly for geometry
    // instead of failing immediately.
    fun withGeometry(action: (PostTemplateGeometry?) -> Unit) {
        val ready = templateGeometry
        if (ready != null) {
            action(ready)
            return
        }
        itemScope.launch {
            action(
                withTimeoutOrNull(GeometryWaitTimeoutMs) {
                    snapshotFlow { templateGeometry }.filterNotNull().first()
                },
            )
        }
    }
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

    // Prefetch the branded export for the post the user is actually viewing, so
    // Share/Download can be instant. Only the active item drives this, so scrolling
    // past posts never piles up encodes; exports outside prev/current/next are
    // cancelled.
    LaunchedEffect(
        post.id,
        post.mediaUrl,
        post.mediaType,
        displayName,
        profileKey,
        templateGeometry,
        retainExportPostIds,
        isActivelyViewed,
    ) {
        if (!isActivelyViewed) return@LaunchedEffect
        val geometry = templateGeometry ?: return@LaunchedEffect
        val retainIds = retainExportPostIds.ifEmpty { setOf(post.id) }
        VisibleBrandedExportCache.retainOnly(retainIds)
        val mediaType = post.mediaType.trim().lowercase()
        if (mediaType == MediaType.VIDEO || mediaType == MediaType.GIF) {
            // Only once the user stays on this post: a fast scroll cancels this
            // effect before any heavy encode starts competing with playback.
            delay(BackgroundExportSettleMs)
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
                isActive = isSettledPage,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ActionButtonSpacing),
        ) {
            HomeActionButton(
                label = exportButtonLabel(
                    isWorking = exportingAction == HomeExportAction.Share,
                    progress = exportProgress,
                    idleLabel = stringResource(R.string.home_whatsapp_share),
                ),
                style = HomeActionButtonStyle.Filled,
                onClick = { withGeometry(onWhatsappShareClick) },
                modifier = Modifier.weight(1f),
            ) {
                ExportButtonLeading(
                    isWorking = exportingAction == HomeExportAction.Share,
                    progress = exportProgress,
                    color = Color.White,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_whatsapp),
                        contentDescription = null,
                        modifier = Modifier.size(ActionButtonIconSize),
                    )
                }
            }
            HomeActionButton(
                label = exportButtonLabel(
                    isWorking = exportingAction == HomeExportAction.Download,
                    progress = exportProgress,
                    idleLabel = stringResource(R.string.home_download),
                ),
                style = HomeActionButtonStyle.Outlined(HomeAccentBlue),
                onClick = { withGeometry(onDownloadClick) },
                modifier = Modifier.weight(1f),
            ) {
                ExportButtonLeading(
                    isWorking = exportingAction == HomeExportAction.Download,
                    progress = exportProgress,
                    color = HomeAccentBlue,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(ActionButtonIconSize),
                    )
                }
            }
            HomeActionButton(
                label = stringResource(R.string.home_change_your_photo_button),
                style = HomeActionButtonStyle.Outlined(
                    contentColor = HomeDeepBlue,
                    borderColor = HomeActionNeutralBorder,
                ),
                onClick = onChangeYourPhotoClick,
                enabled = changePhotoEnabled,
                modifier = Modifier.weight(1f),
            ) {
                PersonEditIcon(modifier = Modifier.size(ActionButtonIconSize))
            }
        }
    }
}

/** Button text: the percentage while a video export reports progress, else [idleLabel]. */
@Composable
private fun exportButtonLabel(
    isWorking: Boolean,
    progress: Int?,
    idleLabel: String,
): String {
    return if (isWorking && progress != null) {
        stringResource(R.string.home_export_progress, progress)
    } else {
        idleLabel
    }
}

internal enum class HomeExportAction { Share, Download }

internal data class HomeExportState(
    val postId: String,
    val action: HomeExportAction,
)

/**
 * Icon slot that swaps to a same-size spinner while this button's export runs;
 * the spinner fills up once the video encoder reports [progress] (0-100).
 */
@Composable
private fun ExportButtonLeading(
    isWorking: Boolean,
    progress: Int? = null,
    color: Color = Color.White,
    icon: @Composable () -> Unit,
) {
    if (isWorking && progress != null) {
        CircularProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.size(ActionButtonIconSize),
            color = color,
            trackColor = color.copy(alpha = 0.3f),
            strokeWidth = 2.dp,
        )
    } else if (isWorking) {
        CircularProgressIndicator(
            modifier = Modifier.size(ActionButtonIconSize),
            color = color,
            strokeWidth = 2.dp,
        )
    } else {
        icon()
    }
}

private sealed interface HomeActionButtonStyle {
    /** Solid green, white content (Share). */
    data object Filled : HomeActionButtonStyle

    /** White with a coloured outline. */
    data class Outlined(
        val contentColor: Color,
        val borderColor: Color = contentColor,
    ) : HomeActionButtonStyle
}

/** Tall action button with the icon stacked above a one-line label. */
@Composable
private fun HomeActionButton(
    label: String,
    style: HomeActionButtonStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(ActionButtonCorner)
    val contentColor = when (style) {
        HomeActionButtonStyle.Filled -> Color.White
        is HomeActionButtonStyle.Outlined -> style.contentColor
    }
    val surfaceModifier = when (style) {
        HomeActionButtonStyle.Filled -> Modifier
            .shadow(elevation = 2.dp, shape = shape)
            .background(HomeShareGreenBrush, shape)
        is HomeActionButtonStyle.Outlined -> Modifier
            .background(HomeSurface, shape)
            .border(width = ActionButtonBorderWidth, color = style.borderColor, shape = shape)
    }
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Column(
            modifier = modifier
                .height(ActionButtonHeight)
                .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
                .then(surfaceModifier)
                .clip(shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            icon()
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                color = contentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Person with a small pencil: "change your photo" (Material has no person_edit). */
@Composable
private fun PersonEditIcon(modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        Icon(
            imageVector = Icons.Rounded.Person,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(ActionButtonIconSize * 0.55f)
                .offset(x = 3.dp, y = 1.dp)
                .background(HomeSurface, CircleShape)
                .padding(1.dp),
        )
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
