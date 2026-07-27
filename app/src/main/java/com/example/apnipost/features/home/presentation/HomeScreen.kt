package com.example.apnipost.features.home.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.apnipost.R
import com.example.apnipost.core.theme.ApniPostTheme
import com.example.apnipost.features.editor.presentation.EditorPreview
import com.example.apnipost.features.editor.presentation.PhotoShape
import com.example.apnipost.features.editor.presentation.TemplateRenderConfig
import com.example.apnipost.features.editor.presentation.renderTemplateBitmap
import com.example.apnipost.features.editor.presentation.saveBitmapToMediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val CardCornerRadius = 16.dp

/**
 * Home is the only working screen (Crafto-style).
 * Change photo opens a bottom sheet; there is no editor page/overlay/navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onProfileClick: () -> Unit = {},
    onLogoutClick: () -> Unit = {},
    /** Restored session display name from [SessionManager]. */
    sessionDisplayName: String = "",
    /** Restored session profile photo URI string from [SessionManager]. */
    sessionProfilePhotoUri: Uri? = null,
    templates: List<Template> = DummyTemplates,
    categories: List<String> = DummyCategories,
) {
    var selectedCategory by rememberSaveable { mutableStateOf(categories.first()) }
    var showPhotoSheet by rememberSaveable { mutableStateOf(false) }
    var selectedUserPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var cropSourceUri by remember { mutableStateOf<Uri?>(null) }
    var cropSourceFromGallery by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val photoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val resolvedDisplayName = sessionDisplayName
        .ifBlank { stringResource(R.string.auth_your_name) }
    val resolvedProfileImage: Any =
        selectedUserPhotoUri ?: sessionProfilePhotoUri ?: R.drawable.profile_dummy

    androidx.compose.runtime.LaunchedEffect(
        sessionDisplayName,
        sessionProfilePhotoUri,
        selectedUserPhotoUri,
        resolvedDisplayName,
    ) {
        com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
            "4_HOME_SCREEN_RESOLVED",
            sessionProfilePhotoUri?.toString(),
            "sessionDisplayName='$sessionDisplayName' selectedUserPhotoUri='$selectedUserPhotoUri' selectedType=${com.example.apnipost.core.session.debug.SessionPhotoDebug.classify(selectedUserPhotoUri?.toString())} sessionPhotoType=${com.example.apnipost.core.session.debug.SessionPhotoDebug.classify(sessionProfilePhotoUri?.toString())} resolvedUsesDummy=${selectedUserPhotoUri == null && sessionProfilePhotoUri == null}",
        )
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        showPhotoSheet = false
        if (uri != null) {
            cropSourceFromGallery = true
            cropSourceUri = uri
        } else if (cropSourceUri != null && cropSourceFromGallery) {
            // Gallery dismissed after Crop Cancel — now safe to leave crop.
            cropSourceUri = null
            cropSourceFromGallery = false
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        showPhotoSheet = false
        val capturedUri = pendingCameraUri
        pendingCameraUri = null
        if (success && capturedUri != null) {
            cropSourceFromGallery = false
            cropSourceUri = capturedUri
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

    val visibleTemplates = remember(selectedCategory, templates) {
        if (selectedCategory == "All") {
            templates
        } else {
            templates.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }
    }

    fun downloadTemplate(template: Template) {
        scope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    val templateImageRes = resolveDrawableRes(context, template.thumbnail)
                    val profileModel: Any = selectedUserPhotoUri
                        ?: sessionProfilePhotoUri
                        ?: R.drawable.profile_dummy
                    val bitmap = renderTemplateBitmap(
                        context = context,
                        templateImageRes = templateImageRes,
                        profileImageModel = profileModel,
                        displayName = resolvedDisplayName,
                        renderConfig = template.renderConfig,
                    )
                    saveBitmapToMediaStore(
                        context = context,
                        bitmap = bitmap,
                        displayName = "ApniPost_${template.id}_${System.currentTimeMillis()}",
                    )
                    bitmap.recycle()
                }.isSuccess
            }
            val message = if (success) {
                context.getString(R.string.home_download_success)
            } else {
                context.getString(R.string.home_download_failed)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareTemplateToWhatsApp(template: Template) {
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

        scope.launch {
            val shareUri = withContext(Dispatchers.IO) {
                runCatching {
                    val templateImageRes = resolveDrawableRes(context, template.thumbnail)
                    val profileModel: Any = selectedUserPhotoUri
                        ?: sessionProfilePhotoUri
                        ?: R.drawable.profile_dummy
                    val bitmap = renderTemplateBitmap(
                        context = context,
                        templateImageRes = templateImageRes,
                        profileImageModel = profileModel,
                        displayName = resolvedDisplayName,
                        renderConfig = template.renderConfig,
                    )
                    val file = File(context.cacheDir, "whatsapp_share_${template.id}.png")
                    FileOutputStream(file).use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    }
                    bitmap.recycle()
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                }.getOrNull()
            }

            if (shareUri == null) {
                Toast.makeText(
                    context,
                    context.getString(R.string.home_download_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(intent)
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
        topBar = {
            HomeTopBar(
                onProfileClick = onProfileClick,
                onLogoutClick = onLogoutClick,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            CategoryChipsRow(
                categories = categories,
                selectedCategory = selectedCategory,
                onCategoryClick = { selectedCategory = it },
                modifier = Modifier.fillMaxWidth(),
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(
                    items = visibleTemplates,
                    key = { it.id },
                ) { template ->
                    TemplateCard(
                        template = template,
                        profileImageModel = resolvedProfileImage,
                        displayName = resolvedDisplayName,
                        onWhatsappShareClick = { shareTemplateToWhatsApp(template) },
                        onDownloadClick = { downloadTemplate(template) },
                        onChangeYourPhotoClick = { showPhotoSheet = true },
                    )
                }
            }
        }
    }

    if (showPhotoSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPhotoSheet = false },
            sheetState = photoSheetState,
        ) {
            ChangePhotoBottomSheetContent(
                onTakePhotoClick = { onTakePhotoClick() },
                onChooseFromLibraryClick = {
                    galleryPickerLauncher.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 32.dp),
            )
        }
    }

    cropSourceUri?.let { sourceUri ->
        key(sourceUri) {
            CropPhotoScreen(
                sourceUri = sourceUri,
                onCancel = {
                    if (cropSourceFromGallery) {
                        // Keep crop visible under the picker so Home never flashes.
                        galleryPickerLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    } else {
                        cropSourceUri = null
                    }
                },
                onChoose = { croppedUri ->
                    selectedUserPhotoUri = croppedUri
                    com.example.apnipost.core.session.debug.SessionPhotoDebug.log(
                        "HOME_CROP_SELECTED_NOT_SAVED_TO_SESSION",
                        croppedUri.toString(),
                        "only updates selectedUserPhotoUri Compose state; SessionManager.saveSession is NOT called",
                    )
                    cropSourceUri = null
                    cropSourceFromGallery = false
                },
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
            modifier = Modifier.padding(bottom = 8.dp),
        )
        TextButton(
            onClick = onTakePhotoClick,
            modifier = Modifier.fillMaxWidth(),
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
        ) {
            Text(
                text = stringResource(R.string.home_choose_from_library),
                modifier = Modifier.fillMaxWidth(),
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun HomeTopBar(
    onProfileClick: () -> Unit,
    onLogoutClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding(),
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
                color = MaterialTheme.colorScheme.primary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = onLogoutClick) {
                    Text(
                        text = stringResource(R.string.home_logout),
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable(onClick = onProfileClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = stringResource(R.string.home_profile_content_description),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChipsRow(
    categories: List<String>,
    selectedCategory: String,
    onCategoryClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(categories) { category ->
            FilterChip(
                selected = category == selectedCategory,
                onClick = { onCategoryClick(category) },
                label = { Text(category) },
            )
        }
    }
}

@Composable
private fun TemplateCard(
    template: Template,
    profileImageModel: Any,
    displayName: String,
    onWhatsappShareClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onChangeYourPhotoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val templateImageRes = remember(template.thumbnail) {
        resolveDrawableRes(context, template.thumbnail)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CardCornerRadius),
        tonalElevation = 1.dp,
        shadowElevation = 2.dp,
    ) {
        Column {
            Box {
                EditorPreview(
                    templateImageRes = templateImageRes,
                    profileImageModel = profileImageModel,
                    displayName = displayName,
                    renderConfig = template.renderConfig,
                    modifier = Modifier.fillMaxWidth(),
                )

                MediaTypeBadge(
                    type = template.type,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onWhatsappShareClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_whatsapp_share),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onDownloadClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.home_download),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                Button(
                    onClick = onChangeYourPhotoClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.home_change_your_photo),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

private fun resolveDrawableRes(context: android.content.Context, name: String): Int {
    if (name.isBlank()) return R.drawable.template_independence_1
    val resId = context.resources.getIdentifier(name, "drawable", context.packageName)
    return resId.takeIf { it != 0 } ?: R.drawable.template_independence_1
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

data class Template(
    val id: String,
    val title: String,
    val category: String,
    val type: String,
    val thumbnail: String,
    val width: Int,
    val height: Int,
    val renderConfig: TemplateRenderConfig = TemplateRenderConfig.Default,
)

// Dummy per-template render metadata. Later these values come from Supabase.
private val BottomRightConfig = TemplateRenderConfig.Default.copy(
    photoXPercent = 0.82f,
    photoYPercent = 0.76f,
    photoSizePercent = 0.22f,
    nameXPercent = 0.82f,
    nameYPercent = 0.9f,
    fontSizePercent = 0.045f,
)

private val BottomLeftConfig = TemplateRenderConfig.Default.copy(
    photoXPercent = 0.18f,
    photoYPercent = 0.84f,
    photoSizePercent = 0.18f,
    photoShape = PhotoShape.ROUNDED_SQUARE,
    photoBorderWidthPercent = 0.008f,
    nameXPercent = 0.55f,
    nameYPercent = 0.82f,
    fontSizePercent = 0.05f,
)

private val CenterLargeConfig = TemplateRenderConfig.Default.copy(
    photoXPercent = 0.5f,
    photoYPercent = 0.7f,
    photoSizePercent = 0.3f,
    nameXPercent = 0.5f,
    nameYPercent = 0.88f,
    fontSizePercent = 0.06f,
)

private val DummyCategories = listOf(
    "All",
    "Trending",
    "Independence Day",
    "Islamic",
    "Birthday",
    "Business",
    "Festival",
    "Politics",
    "Sports",
    "Motivation",
    "More...",
)

private val DummyTemplates = listOf(
    Template("tpl_ind_1", "Tiranga Pride Post", "Independence Day", "IMAGE", "template_independence_1", 1080, 1080),
    Template("tpl_ind_2", "Freedom Day Glow", "Independence Day", "IMAGE", "template_independence_2", 1080, 1080, renderConfig = BottomRightConfig),
    Template("tpl_ind_3", "Jai Hind Story", "Independence Day", "VIDEO", "template_independence_3", 1080, 1080, renderConfig = BottomLeftConfig),
    Template("tpl_isl_1", "Jumma Mubarak", "Islamic", "IMAGE", "template_islamic_1", 1080, 1080, renderConfig = CenterLargeConfig),
    Template("tpl_isl_2", "Eid Greeting", "Islamic", "IMAGE", "template_islamic_2", 1080, 1080, renderConfig = BottomRightConfig),
    Template("tpl_isl_3", "Ramadan Reminder", "Islamic", "GIF", "template_islamic_3", 1080, 1080),
    Template("tpl_bday_1", "Happy Birthday Balloons", "Birthday", "IMAGE", "template_birthday_1", 1080, 1080, renderConfig = BottomLeftConfig),
    Template("tpl_bday_2", "Birthday Bash Invite", "Birthday", "IMAGE", "template_birthday_2", 1080, 1080, renderConfig = CenterLargeConfig),
    Template("tpl_bday_3", "Birthday Wishes Reel", "Birthday", "VIDEO", "template_birthday_3", 1080, 1080),
    Template("tpl_biz_1", "New Offer Card", "Business", "IMAGE", "template_business_1", 1080, 1080),
    Template("tpl_biz_2", "Corporate Announcement", "Business", "IMAGE", "template_business_2", 1080, 1080),
    Template("tpl_biz_3", "Product Launch Promo", "Business", "VIDEO", "template_business_3", 1080, 1080),
    Template("tpl_mot_1", "Rise And Grind", "Motivation", "IMAGE", "template_motivation_1", 1080, 1080),
    Template("tpl_mot_2", "Never Give Up", "Motivation", "IMAGE", "template_motivation_2", 1080, 1080),
    Template("tpl_mot_3", "Success Mindset", "Motivation", "GIF", "template_motivation_3", 1080, 1080),
    Template("tpl_fest_1", "Diwali Rangoli", "Festival", "IMAGE", "template_festival_1", 1080, 1080),
    Template("tpl_fest_2", "Festive Celebration", "Festival", "IMAGE", "template_festival_2", 1080, 1080),
    Template("tpl_fest_3", "Festival Lights GIF", "Festival", "GIF", "template_festival_3", 1080, 1080),
    Template("tpl_pol_1", "Campaign Poster", "Politics", "IMAGE", "template_politics_1", 1080, 1080),
    Template("tpl_pol_2", "Public Meeting Invite", "Politics", "IMAGE", "template_politics_2", 1080, 1080),
    Template("tpl_pol_3", "Vote Awareness", "Politics", "VIDEO", "template_politics_3", 1080, 1080),
    Template("tpl_spt_1", "Match Day Poster", "Sports", "IMAGE", "template_sports_1", 1080, 1080),
    Template("tpl_spt_2", "Victory Celebration", "Sports", "IMAGE", "template_sports_2", 1080, 1080),
    Template("tpl_spt_3", "Tournament Highlights", "Sports", "VIDEO", "template_sports_3", 1080, 1080),
    Template("tpl_tr_1", "Viral Status Pack", "Trending", "IMAGE", "template_trending_1", 1080, 1080),
    Template("tpl_tr_2", "Today's Hot Design", "Trending", "VIDEO", "template_trending_2", 1080, 1080),
    Template("tpl_tr_3", "Trending Reel Cover", "Trending", "GIF", "template_trending_3", 1080, 1080),
    Template("tpl_more_1", "Creator Spotlight", "More...", "IMAGE", "template_more_1", 1080, 1080),
    Template("tpl_more_2", "Coming Soon Pack", "More...", "IMAGE", "template_more_2", 1080, 1080),
    Template("tpl_more_3", "Extra Collection", "More...", "VIDEO", "template_more_3", 1080, 1080),
)

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun HomeScreenPreview() {
    ApniPostTheme {
        HomeScreen()
    }
}
