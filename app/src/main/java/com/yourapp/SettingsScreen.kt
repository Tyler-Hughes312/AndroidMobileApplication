package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "add functionality for a settings screen instead of notifications tab in the top right corner
//          of every screen ... user specific including account information, public/private privacy, login/logout."
// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Centralized reusable settings field colors, bio limits, and shared styling while cleaning repeated settings UI code.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Image
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yourapp.model.User
import com.yourapp.profile.clampAvatarOffset
import com.yourapp.profile.renderAvatarCropBitmap
import com.yourapp.ui.theme.NightLifeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.window.Dialog
import java.net.URL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeSettingsScreen(
    currentUser: User?,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveProfile: (displayName: String?, bio: String?, isPrivate: Boolean, newProfilePhotoBytes: ByteArray?) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var displayName by remember(currentUser?.id) { mutableStateOf(currentUser?.displayName ?: "") }
    var bio by remember(currentUser?.id) { mutableStateOf((currentUser?.bio ?: "").take(MAX_BIO_CHARACTERS)) }
    var isPrivate by remember(currentUser?.id) { mutableStateOf(currentUser?.isPrivate ?: false) }
    var pickedPhotoUri by remember(currentUser?.id) { mutableStateOf<Uri?>(null) }
    var selectedPhotoBytes by remember(currentUser?.id) { mutableStateOf<ByteArray?>(null) }
    var selectedPreviewBitmap by remember(currentUser?.id) { mutableStateOf<Bitmap?>(null) }
    var showCropDialog by remember { mutableStateOf(false) }
    val existingAvatarBitmap = produceState<Bitmap?>(initialValue = null, currentUser?.avatarUrl) {
        value = loadBitmapFromSource(context, currentUser?.avatarUrl)
    }.value
    val previewBitmap = selectedPreviewBitmap ?: existingAvatarBitmap
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        pickedPhotoUri = uri
        showCropDialog = uri != null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = NightLifeStyle.TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = NightLifeStyle.TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NightLifeStyle.ScreenBackground)
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(stringResource(R.string.settings_account_section), fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        stringResource(
                            R.string.settings_email_format,
                            currentUser?.email ?: stringResource(R.string.settings_unknown_email)
                        ),
                        color = NightLifeStyle.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        stringResource(
                            R.string.settings_member_since_format,
                            formatDate(currentUser?.createdAt) ?: stringResource(R.string.settings_unknown_email)
                        ),
                        color = NightLifeStyle.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            imagePickerLauncher.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.Accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (previewBitmap == null) stringResource(R.string.settings_change_profile_photo)
                            else stringResource(R.string.auth_profile_photo_selected)
                        )
                    }
                    previewBitmap?.let { bitmap ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(NightLifeStyle.MutedSurface)
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.settings_profile_photo_preview_content_description),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text(stringResource(R.string.settings_display_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = nightlifeTextFieldColors()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(MAX_BIO_CHARACTERS) },
                        label = { Text(stringResource(R.string.settings_bio_label)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = nightlifeTextFieldColors(),
                        supportingText = {
                            Text(
                                text = "${bio.length}/$MAX_BIO_CHARACTERS",
                                color = NightLifeStyle.TextSecondary
                            )
                        }
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(stringResource(R.string.settings_privacy_section), fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        if (isPrivate) stringResource(R.string.settings_private_account_label)
                        else stringResource(R.string.settings_public_account_label),
                        color = NightLifeStyle.TextSecondary
                    )
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        colors = nightlifeSwitchColors()
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(stringResource(R.string.settings_app_section), fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(stringResource(R.string.settings_coming_soon), color = NightLifeStyle.TextSecondary)
                }
            }

            Button(
                onClick = {
                    onSaveProfile(
                        displayName.trim().takeIf { it.isNotBlank() },
                        bio.trim().take(MAX_BIO_CHARACTERS).takeIf { it.isNotBlank() },
                        isPrivate,
                        selectedPhotoBytes
                    )
                },
                enabled = !isSaving && currentUser != null,
                colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.Accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isSaving) stringResource(R.string.action_saving)
                    else stringResource(R.string.action_save_settings)
                )
            }

            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.AccentDeep),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_logout))
            }
        }
    }

    if (showCropDialog && pickedPhotoUri != null) {
        ProfilePhotoCropDialog(
            sourceUri = pickedPhotoUri!!,
            onDismiss = { showCropDialog = false },
            onConfirm = { croppedBitmap ->
                selectedPreviewBitmap = croppedBitmap
                selectedPhotoBytes = bitmapToJpegBytes(croppedBitmap)
                showCropDialog = false
            }
        )
    }
}

private fun formatDate(epochMillis: Long?): String? {
    if (epochMillis == null) return null
    return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMillis))
}

private const val MAX_BIO_CHARACTERS = 300

@Composable
private fun nightlifeTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = NightLifeStyle.Surface,
    unfocusedContainerColor = NightLifeStyle.Surface,
    focusedBorderColor = NightLifeStyle.Cyan,
    unfocusedBorderColor = NightLifeStyle.MutedSurface,
    focusedLabelColor = NightLifeStyle.Cyan,
    unfocusedLabelColor = NightLifeStyle.TextSecondary,
    focusedTextColor = NightLifeStyle.TextPrimary,
    unfocusedTextColor = NightLifeStyle.TextPrimary,
    cursorColor = NightLifeStyle.Cyan
)

@Composable
private fun nightlifeSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = NightLifeStyle.Cyan,
    checkedTrackColor = NightLifeStyle.AccentDeep,
    uncheckedThumbColor = NightLifeStyle.NavInactive,
    uncheckedTrackColor = NightLifeStyle.MutedSurface,
    uncheckedBorderColor = NightLifeStyle.TextSecondary
)

@Composable
private fun ProfilePhotoCropDialog(
    sourceUri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val sourceBitmap = produceState<Bitmap?>(initialValue = null, sourceUri) {
        value = decodeBitmapFromUri(context, sourceUri)
    }.value
    var zoom by remember(sourceUri) { mutableStateOf(1f) }
    var offsetX by remember(sourceUri) { mutableStateOf(0f) }
    var offsetY by remember(sourceUri) { mutableStateOf(0f) }
    val viewportPx = 280f

    Dialog(onDismissRequest = onDismiss) {
        Card(colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.settings_position_thumbnail_title), fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary)
                Text(stringResource(R.string.settings_position_thumbnail_hint), color = NightLifeStyle.TextSecondary, fontSize = 12.sp)
                Box(
                    modifier = Modifier
                        .size(280.dp)
                        .clip(CircleShape)
                        .background(NightLifeStyle.MutedSurface)
                        .border(1.dp, Color(0xFFCBD5E1), CircleShape)
                ) {
                    sourceBitmap?.let { bitmap ->
                        val baseScale = maxOf(
                            viewportPx / bitmap.width.toFloat(),
                            viewportPx / bitmap.height.toFloat()
                        )
                        val displayScale = baseScale * zoom
                        val clamped = clampAvatarOffset(
                            rawOffsetX = offsetX,
                            rawOffsetY = offsetY,
                            sourceWidth = bitmap.width,
                            sourceHeight = bitmap.height,
                            viewportSize = viewportPx,
                            zoom = zoom
                        )
                        if (clamped.first != offsetX || clamped.second != offsetY) {
                            offsetX = clamped.first
                            offsetY = clamped.second
                        }
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.settings_crop_source_content_description),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    scaleX = displayScale
                                    scaleY = displayScale
                                    translationX = offsetX
                                    translationY = offsetY
                                }
                                .pointerInput(bitmap, zoom) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val next = clampAvatarOffset(
                                            rawOffsetX = offsetX + dragAmount.x,
                                            rawOffsetY = offsetY + dragAmount.y,
                                            sourceWidth = bitmap.width,
                                            sourceHeight = bitmap.height,
                                            viewportSize = viewportPx,
                                            zoom = zoom
                                        )
                                        offsetX = next.first
                                        offsetY = next.second
                                    }
                                }
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.4f),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }
                Text(stringResource(R.string.settings_zoom_label), color = NightLifeStyle.TextSecondary, fontSize = 12.sp)
                Slider(
                    value = zoom,
                    onValueChange = { nextZoom ->
                        zoom = nextZoom
                        sourceBitmap?.let { bitmap ->
                            val next = clampAvatarOffset(
                                rawOffsetX = offsetX,
                                rawOffsetY = offsetY,
                                sourceWidth = bitmap.width,
                                sourceHeight = bitmap.height,
                                viewportSize = viewportPx,
                                zoom = nextZoom
                            )
                            offsetX = next.first
                            offsetY = next.second
                        }
                    },
                    valueRange = 1f..3f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        onClick = {
                            sourceBitmap?.let { bitmap ->
                                val cropped = renderAvatarCropBitmap(
                                    source = bitmap,
                                    viewportSizePx = viewportPx,
                                    offsetX = offsetX,
                                    offsetY = offsetY,
                                    zoom = zoom
                                )
                                onConfirm(cropped)
                            }
                        },
                        enabled = sourceBitmap != null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_use_photo))
                    }
                }
            }
        }
    }
}

private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input)
        }
    }.getOrNull()
}

private fun bitmapToJpegBytes(bitmap: Bitmap): ByteArray {
    val stream = java.io.ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
    return stream.toByteArray()
}

private fun loadBitmapFromSource(context: Context, source: String?): Bitmap? {
    if (source.isNullOrBlank()) return null
    return try {
        when {
            source.startsWith("content://") -> {
                context.contentResolver.openInputStream(Uri.parse(source))?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }
            source.startsWith("http://") || source.startsWith("https://") || source.startsWith("file://") -> {
                URL(source).openStream().use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }
            else -> BitmapFactory.decodeFile(source)
        }
    } catch (_: Exception) {
        null
    }
}
