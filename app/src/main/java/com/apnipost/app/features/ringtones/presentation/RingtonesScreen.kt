package com.apnipost.app.features.ringtones.presentation

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apnipost.app.R
import com.apnipost.app.core.i18n.AppLanguage
import com.apnipost.app.core.i18n.localizedLabel
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.features.home.presentation.AllCategoryName
import com.apnipost.app.features.home.presentation.HomeCategoryChip
import com.apnipost.app.features.ringtones.data.model.Ringtone
import com.apnipost.app.features.ringtones.data.model.RingtoneCategory
import com.apnipost.app.features.ringtones.data.model.RingtoneTarget

// Deep Blue + White branding (same values as Home)
internal val RingtonesDeepBlue = Color(0xFF0B1F4D)
internal val RingtonesAccentBlue = Color(0xFF2F80ED)
internal val RingtonesAccentBlueSoft = Color(0xFF2F80ED).copy(alpha = 0.12f)
internal val RingtonesSurface = Color.White
internal val RingtonesOnSurface = Color(0xFF0F172B)
internal val RingtonesOnSurfaceMuted = Color(0xFF64748B)
internal val RingtonesDivider = Color(0xFFEEF1F6)
internal val RingtonesSuccessGreen = Color(0xFF1B7A33)
private val RingtonesPlayingRow = Color(0xFFF0F6FF)
private val MiniPlayerMuted = Color(0xFFC4D3EC)

private val RingtoneTileSize = 44.dp
private val RingtoneTileCorner = 12.dp
private val SetButtonHeight = 36.dp

/** Everything the Ringtones screen can ask for; implemented by [RingtonesViewModel]. */
interface RingtonesActions {
    fun onBackClick()
    fun onCategorySelected(category: String)
    fun onRetryClick()
    fun onRingtoneClick(ringtone: Ringtone)
    fun onSetClick(ringtone: Ringtone)
    fun onShareClick(ringtone: Ringtone)
    fun onDownloadClick(ringtone: Ringtone)
    fun onOpenSettingsClick()
    fun onUndoClick()
    fun onDismissSheet()
}

/**
 * Ringtone catalog: category chips over a compact list, a mini player for the
 * current preview, and the Set / permission / success sheets.
 */
@Composable
fun RingtonesScreen(
    uiState: RingtonesUiState,
    actions: RingtonesActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = RingtonesSurface,
        topBar = { RingtonesTopBar(onBackClick = actions::onBackClick) },
        bottomBar = {
            uiState.preview?.let { preview ->
                val busyHere = uiState.workRingtoneId == preview.ringtone.id && uiState.sheet == null
                MiniPlayer(
                    preview = preview,
                    work = if (busyHere) uiState.work else null,
                    isEnabled = uiState.work == null,
                    onPlayPauseClick = { actions.onRingtoneClick(preview.ringtone) },
                    onShareClick = { actions.onShareClick(preview.ringtone) },
                    onDownloadClick = { actions.onDownloadClick(preview.ringtone) },
                    onSetClick = { actions.onSetClick(preview.ringtone) },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (uiState.ringtones.isNotEmpty()) {
                CategoryRow(
                    categories = uiState.categories,
                    selectedCategory = uiState.selectedCategory,
                    onCategorySelected = actions::onCategorySelected,
                )
            }
            val visible = uiState.visibleRingtones
            when {
                uiState.isLoading && uiState.ringtones.isEmpty() -> LoadingState()
                uiState.hasError && uiState.ringtones.isEmpty() -> MessageState(
                    icon = Icons.Rounded.WifiOff,
                    message = stringResource(R.string.ringtones_error),
                    actionLabel = stringResource(R.string.ringtones_retry),
                    onActionClick = actions::onRetryClick,
                )
                visible.isEmpty() -> MessageState(
                    icon = Icons.Rounded.MusicOff,
                    message = stringResource(R.string.ringtones_empty),
                )
                else -> RingtoneList(
                    ringtones = visible,
                    preview = uiState.preview,
                    settingRingtoneId = uiState.workRingtoneId
                        .takeIf { uiState.work == RingtoneWork.Setting },
                    isBusy = uiState.work != null,
                    appliedTargets = uiState.appliedTargets,
                    categoryLabel = uiState::categoryLabel,
                    onRingtoneClick = actions::onRingtoneClick,
                    onSetClick = actions::onSetClick,
                )
            }
        }
    }

    uiState.sheet?.let { sheet ->
        RingtoneSheetHost(
            sheet = sheet,
            work = uiState.work,
            preview = uiState.preview,
            actions = actions,
        )
    }
}

@Composable
private fun RingtonesTopBar(onBackClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding(),
        color = RingtonesSurface,
        tonalElevation = 1.dp,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.ringtones_back_content_description),
                    tint = RingtonesDeepBlue,
                )
            }
            Text(
                text = stringResource(R.string.ringtones_title),
                color = RingtonesDeepBlue,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ringtoneCategoryDisplayName(category: RingtoneCategory): String {
    if (category.name == AllCategoryName) {
        return stringResource(R.string.category_all)
    }
    return localizedLabel(
        english = category.name,
        hindi = category.label.takeIf { it != category.name },
        language = AppLanguage.currentTag(),
    )
}

@Composable
private fun CategoryRow(
    categories: List<RingtoneCategory>,
    selectedCategory: String,
    onCategorySelected: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(categories, key = { it.name }) { category ->
            HomeCategoryChip(
                label = ringtoneCategoryDisplayName(category),
                icon = ringtoneCategoryIcon(category.name),
                selected = category.name == selectedCategory,
                onClick = { onCategorySelected(category.name) },
            )
        }
    }
}

@Composable
private fun RingtoneList(
    ringtones: List<Ringtone>,
    preview: PreviewState?,
    settingRingtoneId: String?,
    isBusy: Boolean,
    appliedTargets: Map<String, Set<RingtoneTarget>>,
    categoryLabel: (String) -> String,
    onRingtoneClick: (Ringtone) -> Unit,
    onSetClick: (Ringtone) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(ringtones, key = { it.id }) { ringtone ->
            val isCurrent = preview?.ringtone?.id == ringtone.id
            RingtoneRow(
                ringtone = ringtone,
                isCurrent = isCurrent,
                isPlaying = isCurrent && preview?.isPlaying == true,
                isBuffering = isCurrent && preview?.isBuffering == true,
                isSetting = settingRingtoneId == ringtone.id,
                setEnabled = !isBusy,
                appliedTargets = appliedTargets[ringtone.id].orEmpty(),
                categoryLabel = categoryLabel(ringtone.category),
                onClick = { onRingtoneClick(ringtone) },
                onSetClick = { onSetClick(ringtone) },
            )
            HorizontalDivider(color = RingtonesDivider)
        }
    }
}

@Composable
private fun RingtoneRow(
    ringtone: Ringtone,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isSetting: Boolean,
    setEnabled: Boolean,
    appliedTargets: Set<RingtoneTarget>,
    categoryLabel: String,
    onClick: () -> Unit,
    onSetClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) RingtonesPlayingRow else RingtonesSurface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(RingtoneTileSize)
                .clip(RoundedCornerShape(RingtoneTileCorner))
                .background(if (isCurrent) RingtonesAccentBlue else RingtonesAccentBlueSoft),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isBuffering -> CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp,
                )
                isPlaying -> EqualizerBars(
                    contentDescription = stringResource(R.string.ringtones_pause_content_description),
                )
                else -> Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        R.string.ringtones_play_content_description,
                        ringtone.title,
                    ),
                    tint = if (isCurrent) Color.White else RingtonesAccentBlue,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ringtone.title,
                color = if (isCurrent) RingtonesAccentBlue else RingtonesOnSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$categoryLabel · " +
                    formatDuration(ringtone.durationSec),
                color = RingtonesOnSurfaceMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            appliedBadgeRes(appliedTargets)?.let { res ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(res),
                    color = RingtonesSuccessGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        OutlinedButton(
            onClick = onSetClick,
            enabled = setEnabled,
            modifier = Modifier.height(SetButtonHeight),
            shape = RoundedCornerShape(percent = 50),
            border = BorderStroke(1.5.dp, RingtonesAccentBlue),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = RingtonesAccentBlue,
                disabledContentColor = RingtonesAccentBlue.copy(alpha = 0.5f),
            ),
        ) {
            if (isSetting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = RingtonesAccentBlue,
                    strokeWidth = 2.dp,
                )
            } else {
                Text(
                    text = stringResource(R.string.ringtones_set),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** "✓ कॉल पर लगी" on the tone that is the phone's call ringtone right now. */
private fun appliedBadgeRes(targets: Set<RingtoneTarget>): Int? =
    if (RingtoneTarget.CALL in targets) R.string.ringtones_applied_call else null

/** Four bouncing bars: "this one is playing". */
@Composable
private fun EqualizerBars(contentDescription: String) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val heights = listOf(0.55f, 1f, 0.35f, 0.8f).mapIndexed { index, start ->
        transition.animateFloat(
            initialValue = start,
            targetValue = 1.15f - start,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 380 + index * 70),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "bar$index",
        )
    }
    Row(
        modifier = Modifier
            .height(18.dp)
            .semantics { this.contentDescription = contentDescription },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        heights.forEach { fraction ->
            val value by fraction
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(value.coerceIn(0.2f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White),
            )
        }
    }
}

@Composable
private fun MiniPlayer(
    preview: PreviewState,
    /** Action running for this ringtone, shown as a spinner on its button. */
    work: RingtoneWork?,
    isEnabled: Boolean,
    onPlayPauseClick: () -> Unit,
    onShareClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onSetClick: () -> Unit,
) {
    Surface(color = RingtonesDeepBlue, shadowElevation = 8.dp) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            LinearProgressIndicator(
                progress = { preview.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = Color(0xFF8FB8F5),
                trackColor = Color.White.copy(alpha = 0.2f),
                strokeCap = StrokeCap.Butt,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(role = Role.Button, onClick = onPlayPauseClick),
                    contentAlignment = Alignment.Center,
                ) {
                    if (preview.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = RingtonesDeepBlue,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = if (preview.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(
                                if (preview.isPlaying) {
                                    R.string.ringtones_pause_content_description
                                } else {
                                    R.string.ringtones_resume_content_description
                                },
                            ),
                            tint = RingtonesDeepBlue,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preview.ringtone.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatDuration((preview.positionMs / 1000).toInt())} / " +
                            formatDuration((preview.durationMs / 1000).toInt()),
                        color = MiniPlayerMuted,
                        fontSize = 11.sp,
                    )
                }
                MiniPlayerIconButton(
                    icon = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.ringtones_share_content_description),
                    isWorking = work == RingtoneWork.Sharing,
                    enabled = isEnabled,
                    onClick = onShareClick,
                )
                MiniPlayerIconButton(
                    icon = Icons.Rounded.Download,
                    contentDescription = stringResource(R.string.ringtones_download_content_description),
                    isWorking = work == RingtoneWork.Downloading,
                    enabled = isEnabled,
                    onClick = onDownloadClick,
                )
                Spacer(modifier = Modifier.width(4.dp))
                Button(
                    onClick = onSetClick,
                    enabled = isEnabled,
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(percent = 50),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RingtonesAccentBlue,
                        disabledContainerColor = RingtonesAccentBlue.copy(alpha = 0.6f),
                        disabledContentColor = Color.White,
                    ),
                ) {
                    if (work == RingtoneWork.Setting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.ringtones_set),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerIconButton(
    icon: ImageVector,
    contentDescription: String,
    isWorking: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        if (isWorking) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = Color.White,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(40.dp),
            color = RingtonesAccentBlue,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.ringtones_loading),
            color = RingtonesOnSurfaceMuted,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun MessageState(
    icon: ImageVector,
    message: String,
    actionLabel: String? = null,
    onActionClick: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(RingtonesAccentBlueSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RingtonesAccentBlue,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = message,
            color = RingtonesOnSurface,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null) {
            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = onActionClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RingtonesAccentBlue),
            ) {
                Text(text = actionLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** 23 → "0:23", 75 → "1:15". */
internal fun formatDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return "%d:%02d".format(safe / 60, safe % 60)
}

@Preview(showBackground = true)
@Composable
private fun RingtonesScreenPreview() {
    val ringtones = listOf(
        Ringtone("1", "Ram Siya Ram", "Instrumental", "", 23, ""),
        Ringtone("2", "Durga Puja", "Durga", "", 24, ""),
    )
    ApniPostTheme {
        RingtonesScreen(
            uiState = RingtonesUiState(
                isLoading = false,
                ringtones = ringtones,
                categories = listOf(
                    AllRingtoneCategory,
                    RingtoneCategory("Instrumental", "धुन"),
                    RingtoneCategory("Durga", "दुर्गा"),
                ),
                preview = PreviewState(ringtones[0], isPlaying = true, positionMs = 9_000, durationMs = 23_000),
                appliedTargets = mapOf("2" to setOf(RingtoneTarget.CALL)),
            ),
            actions = PreviewRingtonesActions,
        )
    }
}

internal object PreviewRingtonesActions : RingtonesActions {
    override fun onBackClick() = Unit
    override fun onCategorySelected(category: String) = Unit
    override fun onRetryClick() = Unit
    override fun onRingtoneClick(ringtone: Ringtone) = Unit
    override fun onSetClick(ringtone: Ringtone) = Unit
    override fun onShareClick(ringtone: Ringtone) = Unit
    override fun onDownloadClick(ringtone: Ringtone) = Unit
    override fun onOpenSettingsClick() = Unit
    override fun onUndoClick() = Unit
    override fun onDismissSheet() = Unit
}
