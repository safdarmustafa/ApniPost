package com.example.apnipost.core.image

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.example.apnipost.core.image.optimizer.ImageOptimizer
import kotlinx.coroutines.launch

/**
 * Shared gallery → crop → optimize pipeline.
 *
 * Callers receive a local optimized [Uri]. Screens must not implement
 * optimization — that belongs solely to [ImageOptimizer].
 *
 * Does not upload, call APIs, or update session.
 */
@Composable
fun rememberImageSelectionLauncher(
    onImageReady: (Uri) -> Unit,
    onPickerDismissedWithoutSelection: (() -> Unit)? = null,
): ImagePickerCropLauncher {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val optimizer = remember(context.applicationContext) {
        ImageOptimizer(context.applicationContext)
    }
    val onImageReadyState = rememberUpdatedState(onImageReady)

    return rememberImagePickerCropLauncher(
        onCropped = { croppedUri ->
            // Deliver immediately so Save never races a null selection while optimize runs.
            onImageReadyState.value(croppedUri)
            scope.launch {
                val optimizedUri = runCatching { optimizer.optimize(croppedUri) }.getOrNull()
                if (optimizedUri != null && optimizedUri != croppedUri) {
                    onImageReadyState.value(optimizedUri)
                }
            }
        },
        onPickerDismissedWithoutSelection = onPickerDismissedWithoutSelection,
    )
}
