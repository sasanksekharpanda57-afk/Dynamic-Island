package com.harshit.dynamicisland.ui.cards

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harshit.dynamicisland.feature.notes.EssentialSpaceNoteManager
import com.harshit.dynamicisland.ui.components.performIslandHaptic
import kotlinx.coroutines.delay

/**
 * Compact Quick-Note bridge tile rendered inside the expanded Drop Shelf when enabled.
 * Requests overlay window focus (clearing FLAG_NOT_FOCUSABLE) strictly while editing and
 * always restores FLAG_NOT_FOCUSABLE immediately on collapse, save, share, or dispose.
 */
@Composable
fun EssentialSpaceQuickNoteTile(
    isEditing: Boolean,
    hapticsEnabled: Boolean,
    onEditingChange: (Boolean) -> Unit,
    onRequestInputFocus: (Boolean) -> Unit,
    onClosePanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(context) {
        EssentialSpaceNoteManager.init(context)
    }

    val notes by EssentialSpaceNoteManager.notesFlow.collectAsState()
    val draftText by EssentialSpaceNoteManager.draftTextFlow.collectAsState()
    val latestNote = notes.firstOrNull()
    val essentialInstalled = remember(context) {
        EssentialSpaceNoteManager.isEssentialSpaceInstalled(context)
    }
    var justSaved by remember { mutableStateOf(false) }

    LaunchedEffect(justSaved) {
        if (justSaved) {
            delay(1400L)
            justSaved = false
        }
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            onRequestInputFocus(true)
            delay(90L)
            try {
                focusRequester.requestFocus()
                keyboardController?.show()
            } catch (_: Throwable) {
            }
        } else {
            keyboardController?.hide()
            onRequestInputFocus(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onRequestInputFocus(false)
        }
    }

    val accent = Color(0xFF7DD3FC)
    val surfaceColor = Color(0xA6101520)

    if (!isEditing) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(surfaceColor)
                .border(0.65.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(11.dp))
                .clickable {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                    onEditingChange(true)
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.EditNote,
                contentDescription = "Quick Note",
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (justSaved) "Saved offline ✓" else "Quick Note",
                    color = if (justSaved) Color(0xFF4ADE80) else accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = latestNote?.text ?: "Tap to jot reminder · Essential Space",
                    color = if (latestNote != null) Color.White else Color(0xFF9898A4),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (latestNote != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f))
                        .border(0.6.dp, accent.copy(alpha = 0.40f), CircleShape)
                        .clickable {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                            EssentialSpaceNoteManager.shareNote(context, latestNote.text)
                            onClosePanel()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share to Essential Space",
                        tint = Color(0xFFE0F2FE),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            if (essentialInstalled) {
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                            EssentialSpaceNoteManager.launchEssentialSpace(context)
                            onClosePanel()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open Essential Space",
                        tint = Color(0xFFE4E4EA),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceColor)
                .border(0.75.dp, accent.copy(alpha = 0.46f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "QUICK NOTE",
                    color = accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close Note",
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier
                        .size(15.dp)
                        .clickable {
                            keyboardController?.hide()
                            onRequestInputFocus(false)
                            onEditingChange(false)
                        }
                )
            }

            Spacer(Modifier.height(5.dp))

            BasicTextField(
                value = draftText,
                onValueChange = { EssentialSpaceNoteManager.updateDraft(it) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (draftText.isNotBlank()) {
                            EssentialSpaceNoteManager.saveNote(context, draftText)
                            justSaved = true
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                        }
                        keyboardController?.hide()
                        onRequestInputFocus(false)
                        onEditingChange(false)
                    }
                ),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0B0F17))
                            .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draftText.isEmpty()) {
                            Text(
                                text = "Jot a short reminder...",
                                color = Color(0xFF71717A),
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val canSave = draftText.isNotBlank()
                val shareSource = draftText.ifBlank { latestNote?.text.orEmpty() }
                val canShare = shareSource.isNotBlank()

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (canSave) Color(0x3330D158) else Color.White.copy(alpha = 0.06f))
                        .border(
                            0.6.dp,
                            if (canSave) Color(0x8830D158) else Color.White.copy(alpha = 0.10f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(enabled = canSave) {
                            EssentialSpaceNoteManager.saveNote(context, draftText)
                            justSaved = true
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                            keyboardController?.hide()
                            onRequestInputFocus(false)
                            onEditingChange(false)
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        tint = if (canSave) Color(0xFF4ADE80) else Color(0xFF6B7280),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Save",
                        color = if (canSave) Color(0xFFDCFCE7) else Color(0xFF6B7280),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (canShare) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
                        .border(
                            0.6.dp,
                            if (canShare) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(enabled = canShare) {
                            val toShare = if (draftText.isNotBlank()) {
                                EssentialSpaceNoteManager.saveNote(context, draftText)?.text ?: draftText
                            } else {
                                latestNote?.text.orEmpty()
                            }
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                            keyboardController?.hide()
                            onRequestInputFocus(false)
                            onEditingChange(false)
                            EssentialSpaceNoteManager.shareNote(context, toShare)
                            onClosePanel()
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = if (canShare) Color(0xFFE0F2FE) else Color(0xFF6B7280),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Share",
                        color = if (canShare) Color.White else Color(0xFF6B7280),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.weight(1f))

                if (essentialInstalled) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                            .clickable {
                                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                keyboardController?.hide()
                                onRequestInputFocus(false)
                                onEditingChange(false)
                                EssentialSpaceNoteManager.launchEssentialSpace(context)
                                onClosePanel()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = Color(0xFFE4E4EA),
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "Space",
                            color = Color(0xFFE4E4EA),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
