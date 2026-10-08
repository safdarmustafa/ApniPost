package com.apnipost.app.features.ringtones.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apnipost.app.R

private val ShareGreen = Color(0xFF25A244)
private val SuccessGreenSoft = Color(0xFFE6F5EA)
private val SoftPanel = Color(0xFFF6F8FC)
private val SoftPanelBorder = Color(0xFFE3E8F0)
private val NeutralBorder = Color(0xFFC5CBD6)
private val BodyMuted = Color(0xFF475569)
private val ChevronMuted = Color(0xFF94A3B8)

/** Hosts whichever sheet [sheet] names; dismissing it (swipe / back / scrim) calls onDismissSheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RingtoneSheetHost(
    sheet: RingtoneSheet,
    work: RingtoneWork?,
    preview: PreviewState?,
    actions: RingtonesActions,
) {
    val currentWork by rememberUpdatedState(work)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        // Never close the sheet halfway through setting the ringtone.
        confirmValueChange = { currentWork != RingtoneWork.Setting },
    )
    ModalBottomSheet(
        onDismissRequest = actions::onDismissSheet,
        sheetState = sheetState,
        containerColor = RingtonesSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        ) {
            when (sheet) {
                is RingtoneSheet.Permission -> PermissionContent(work = work, actions = actions)
                is RingtoneSheet.Success -> SuccessContent(
                    sheet = sheet,
                    work = work,
                    isPreviewPlaying = preview?.ringtone?.id == sheet.ringtone.id && preview?.isPlaying == true,
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.PermissionContent(work: RingtoneWork?, actions: RingtonesActions) {
    Box(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .size(64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(RingtonesAccentBlueSoft),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = RingtonesAccentBlue,
            modifier = Modifier.size(32.dp),
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.ringtones_permission_title),
        color = RingtonesDeepBlue,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.ringtones_permission_body),
        color = BodyMuted,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(18.dp))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SoftPanel)
            .border(1.dp, SoftPanelBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PermissionStep(number = "1", text = stringResource(R.string.ringtones_permission_step_open))
        PermissionStep(number = "2", text = stringResource(R.string.ringtones_permission_step_toggle))
        // Picture of the switch they will see, so they know what to look for.
        Row(
            modifier = Modifier
                .padding(start = 34.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(RingtonesSurface)
                .border(1.dp, SoftPanelBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.ringtones_permission_toggle_label),
                color = RingtonesOnSurface,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = true,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = RingtonesAccentBlue,
                    checkedThumbColor = Color.White,
                ),
            )
        }
    }
    Spacer(modifier = Modifier.height(18.dp))
    // Back from settings with the switch on, the set runs straight away.
    val isSetting = work == RingtoneWork.Setting
    Button(
        onClick = actions::onOpenSettingsClick,
        enabled = !isSetting,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = RingtonesAccentBlue,
            disabledContainerColor = RingtonesAccentBlue,
        ),
    ) {
        if (isSetting) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Color.White,
                strokeWidth = 2.5.dp,
            )
        } else {
            Text(
                text = stringResource(R.string.ringtones_permission_open),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
    TextButton(
        onClick = actions::onDismissSheet,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Text(
            text = stringResource(R.string.ringtones_permission_later),
            color = BodyMuted,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PermissionStep(number: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(RingtonesDeepBlue),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = number, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = text, color = RingtonesOnSurface, fontSize = 13.sp)
    }
}

@Composable
private fun ColumnScope.SuccessContent(
    sheet: RingtoneSheet.Success,
    work: RingtoneWork?,
    isPreviewPlaying: Boolean,
    actions: RingtonesActions,
) {
    Box(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .size(72.dp)
            .clip(CircleShape)
            .background(SuccessGreenSoft),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = RingtonesSuccessGreen,
            modifier = Modifier.size(38.dp),
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.ringtones_success_title),
        color = RingtonesDeepBlue,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.ringtones_success_body_call, sheet.ringtone.title),
        color = BodyMuted,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(modifier = Modifier.height(16.dp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SoftPanel)
            .border(1.dp, SoftPanelBorder, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button) { actions.onRingtoneClick(sheet.ringtone) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(RingtonesAccentBlue),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = stringResource(R.string.ringtones_success_listen),
                color = RingtonesOnSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.ringtones_success_listen_hint),
                color = BodyMuted,
                fontSize = 12.sp,
            )
        }
    }
    Spacer(modifier = Modifier.height(16.dp))

    SheetButton(
        label = stringResource(R.string.ringtones_success_share),
        filledColor = ShareGreen,
        isWorking = work == RingtoneWork.Sharing,
        enabled = work == null,
        onClick = { actions.onShareClick(sheet.ringtone) },
        modifier = Modifier.fillMaxWidth(),
        height = 52,
    )
    if (sheet.canUndo) {
        Spacer(modifier = Modifier.height(8.dp))
        SheetButton(
            label = stringResource(R.string.ringtones_success_undo),
            outlineColor = NeutralBorder,
            contentColor = RingtonesDeepBlue,
            isWorking = work == RingtoneWork.Restoring,
            enabled = work == null,
            onClick = actions::onUndoClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    TextButton(
        onClick = actions::onDismissSheet,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        Text(
            text = stringResource(R.string.ringtones_success_done),
            color = BodyMuted,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Filled (when [filledColor] is set) or outlined button with an inline spinner. */
@Composable
private fun SheetButton(
    label: String,
    isWorking: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filledColor: Color? = null,
    outlineColor: Color = RingtonesAccentBlue,
    contentColor: Color = outlineColor,
    height: Int = 48,
) {
    val content: @Composable () -> Unit = {
        if (isWorking) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = if (filledColor != null) Color.White else contentColor,
                strokeWidth = 2.dp,
            )
        } else {
            Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    if (filledColor != null) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(height.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = filledColor,
                contentColor = Color.White,
                disabledContainerColor = filledColor.copy(alpha = 0.6f),
                disabledContentColor = Color.White,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) { content() }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.height(height.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, outlineColor),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) { content() }
    }
}
