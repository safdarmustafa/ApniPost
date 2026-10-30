package com.apnipost.app.core.image

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.PermissionChecker
import androidx.compose.ui.platform.LocalContext

/**
 * Shared gallery → crop pipeline used by Home and Edit Profile.
 *
 * Call [launchGallery] to open the system photo picker. After the user crops,
 * [onCropped] receives a local cache-file [Uri]. Nothing is uploaded or persisted.
 *
 * Optional [startCrop] opens [CropPhotoScreen] for an already-selected Uri
 * (e.g. camera capture on Home) so crop UI stays single-sourced.
 */
@Stable
class ImagePickerCropLauncher internal constructor(
    private val launchGalleryInternal: () -> Unit,
    private val startCropInternal: (Uri) -> Unit,
) {
    fun launchGallery() = launchGalleryInternal()

    fun startCrop(uri: Uri) = startCropInternal(uri)
}

/**
 * Remembers the shared picker+crop launcher and hosts [CropPhotoScreen] in composition.
 * Must be called from a Composable that remains in the tree while crop is shown.
 */
@Composable
fun rememberImagePickerCropLauncher(
    onCropped: (Uri) -> Unit,
    onPickerDismissedWithoutSelection: (() -> Unit)? = null,
): ImagePickerCropLauncher {
    val context = LocalContext.current
    var cropSourceUri by remember { mutableStateOf<Uri?>(null) }
    var cropSourceFromGallery by remember { mutableStateOf(false) }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            cropSourceFromGallery = true
            cropSourceUri = uri
        } else if (cropSourceUri != null && cropSourceFromGallery) {
            // Gallery dismissed after Crop Cancel — leave crop safely.
            cropSourceUri = null
            cropSourceFromGallery = false
            onPickerDismissedWithoutSelection?.invoke()
        } else {
            onPickerDismissedWithoutSelection?.invoke()
        }
    }

    // On Android 12 and below, READ_EXTERNAL_STORAGE may be required for the
    // picker fallback (PickVisualMedia falls back to ACTION_GET_CONTENT on older OS).
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        // Launch picker regardless of grant result — PickVisualMedia manages its own
        // access on Android 11+; on older OS the grant helps the fallback picker.
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    fun openGallery() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            val perm = Manifest.permission.READ_EXTERNAL_STORAGE
            val granted = ContextCompat.checkSelfPermission(context, perm) ==
                PermissionChecker.PERMISSION_GRANTED
            if (!granted) {
                storagePermissionLauncher.launch(perm)
                return
            }
        }
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    cropSourceUri?.let { sourceUri ->
        key(sourceUri) {
            CropPhotoScreen(
                sourceUri = sourceUri,
                onCancel = {
                    if (cropSourceFromGallery) {
                        // Keep crop visible under the picker to avoid UI flash.
                        openGallery()
                    } else {
                        cropSourceUri = null
                    }
                },
                onChoose = { croppedUri ->
                    cropSourceUri = null
                    cropSourceFromGallery = false
                    onCropped(croppedUri)
                },
            )
        }
    }

    return ImagePickerCropLauncher(
        launchGalleryInternal = { openGallery() },
        startCropInternal = { uri ->
            cropSourceFromGallery = false
            cropSourceUri = uri
        },
    )
}
