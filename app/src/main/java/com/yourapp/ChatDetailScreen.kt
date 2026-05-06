package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "backend and MVVM for the chats is built out" → Chat detail screen: messages list, send field, ViewModel.selectThread/sendMessage, onBack.
// Prompt:; "help me implement navigation between followers, following,, and posts"
// Prompt:: "How do I link photos to a new post button"
// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Replaced chat title/actions/placeholders/content descriptions with string resources and reused shared NightLife styling.

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.yourapp.model.ChatMessage
import com.yourapp.viewmodel.ChatViewModel
import com.yourapp.viewmodel.ChatViewModelFactory
import androidx.compose.ui.graphics.Color
import android.widget.VideoView
import kotlinx.coroutines.launch
import com.yourapp.ui.theme.NightLifeStyle

private data class PendingMediaMessage(
    val id: String,
    val localUri: Uri,
    val mediaType: String,
    val caption: String,
    val isFromMe: Boolean = true,
    val status: String = "uploading"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeChatDetailScreen(
    threadId: Long,
    currentUserId: String,
    onOpenSettings: () -> Unit = {},
    onBack: () -> Unit
) {
    val androidApplication = LocalContext.current.applicationContext as Application
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(androidApplication))
    val messages by viewModel.messages.collectAsState(initial = emptyList())
    val participants by viewModel.participants.collectAsState(initial = emptyList())
    val participantDisplayNames by viewModel.participantDisplayNames.collectAsState(initial = emptyMap())
    var inputText by remember { mutableStateOf("") }
    var fullScreenMediaUrl by remember { mutableStateOf<String?>(null) }
    var fullScreenMediaType by remember { mutableStateOf<String?>(null) }
    val pendingMedia = remember { mutableStateListOf<PendingMediaMessage>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let {
            val pendingId = "pending_${System.currentTimeMillis()}"
            val pending = PendingMediaMessage(
                id = pendingId,
                localUri = it,
                mediaType = "image",
                caption = inputText.trim(),
                status = "uploading"
            )
            pendingMedia.add(pending)
            viewModel.sendMediaMessage(threadId, currentUserId, it, "image", inputText.trim()) { success ->
                val pendingMessageIndex = pendingMedia.indexOfFirst { pendingMessage -> pendingMessage.id == pendingId }
                if (pendingMessageIndex >= 0) {
                    if (success) pendingMedia.removeAt(pendingMessageIndex)
                    else pendingMedia[pendingMessageIndex] = pendingMedia[pendingMessageIndex].copy(status = "failed")
                }
            }
        }
        inputText = ""
    }
    val videoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let {
            val pendingId = "pending_${System.currentTimeMillis()}"
            val pending = PendingMediaMessage(
                id = pendingId,
                localUri = it,
                mediaType = "video",
                caption = inputText.trim(),
                status = "uploading"
            )
            pendingMedia.add(pending)
            viewModel.sendMediaMessage(threadId, currentUserId, it, "video", inputText.trim()) { success ->
                val pendingMessageIndex = pendingMedia.indexOfFirst { pendingMessage -> pendingMessage.id == pendingId }
                if (pendingMessageIndex >= 0) {
                    if (success) pendingMedia.removeAt(pendingMessageIndex)
                    else pendingMedia[pendingMessageIndex] = pendingMedia[pendingMessageIndex].copy(status = "failed")
                }
            }
        }
        inputText = ""
    }

    LaunchedEffect(threadId) {
        viewModel.openThreadForUser(threadId, currentUserId)
    }
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            scope.launch { listState.animateScrollToItem(messages.lastIndex) }
        }
    }
    val isGroupChat = participants.size > 2

    Column(modifier = Modifier.fillMaxSize().background(NightLifeStyle.ScreenBackground)) {
        TopAppBar(
            title = {
                Text(
                    stringResource(R.string.chat_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = NightLifeStyle.TextPrimary
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = NightLifeStyle.Cyan
                    )
                }
            },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.action_settings),
                        tint = NightLifeStyle.TextSecondary
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface)
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { chatMessage ->
                MessageRow(
                    message = chatMessage,
                    isFromMe = chatMessage.senderId == currentUserId,
                    isGroupChat = isGroupChat,
                    senderLabel = participantDisplayNames[chatMessage.senderId] ?: chatMessage.senderId,
                    onMediaTap = { mediaUrl, mediaType ->
                        fullScreenMediaUrl = mediaUrl
                        fullScreenMediaType = mediaType
                    }
                )
            }
            items(pendingMedia, key = { it.id }) { pending ->
                PendingMediaRow(
                    pending = pending,
                    onRetry = {
                        val index = pendingMedia.indexOfFirst { item -> item.id == pending.id }
                        if (index >= 0) pendingMedia[index] = pending.copy(status = "uploading")
                        viewModel.sendMediaMessage(
                            threadId = threadId,
                            senderId = currentUserId,
                            localUri = pending.localUri,
                            mediaType = pending.mediaType,
                            caption = pending.caption
                        ) { success ->
                            val latest = pendingMedia.indexOfFirst { item -> item.id == pending.id }
                            if (latest >= 0) {
                                if (success) pendingMedia.removeAt(latest)
                                else pendingMedia[latest] = pendingMedia[latest].copy(status = "failed")
                            }
                        }
                    },
                    onMediaTap = {
                        fullScreenMediaUrl = pending.localUri.toString()
                        fullScreenMediaType = pending.mediaType
                    }
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    imagePickerLauncher.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                }
            ) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = stringResource(R.string.chat_send_photo_content_description), tint = NightLifeStyle.Cyan)
            }
            IconButton(
                onClick = {
                    videoPickerLauncher.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.VideoOnly
                        )
                    )
                }
            ) {
                Icon(Icons.Filled.Videocam, contentDescription = stringResource(R.string.chat_send_video_content_description), tint = NightLifeStyle.Cyan)
            }
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text(stringResource(R.string.chat_message_placeholder)) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NightLifeStyle.Surface,
                    unfocusedContainerColor = NightLifeStyle.Surface,
                    focusedBorderColor = NightLifeStyle.Cyan,
                    unfocusedBorderColor = NightLifeStyle.TextSecondary,
                    focusedTextColor = NightLifeStyle.TextPrimary,
                    unfocusedTextColor = NightLifeStyle.TextPrimary,
                    focusedPlaceholderColor = NightLifeStyle.TextSecondary,
                    unfocusedPlaceholderColor = NightLifeStyle.TextSecondary,
                    cursorColor = NightLifeStyle.Cyan
                )
            )
            IconButton(
                onClick = {
                    if (inputText.isNotBlank()) {
                        viewModel.sendMessage(threadId, currentUserId, inputText.trim())
                        inputText = ""
                    }
                }
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.action_send),
                    tint = if (inputText.isBlank()) NightLifeStyle.TextSecondary else NightLifeStyle.Cyan
                )
            }
        }
    }
    if (!fullScreenMediaUrl.isNullOrBlank() && !fullScreenMediaType.isNullOrBlank()) {
        FullscreenMediaViewer(
            mediaUrl = fullScreenMediaUrl!!,
            mediaType = fullScreenMediaType!!,
            onDismiss = {
                fullScreenMediaUrl = null
                fullScreenMediaType = null
            }
        )
    }
}

@Composable
private fun MessageRow(
    message: ChatMessage,
    isFromMe: Boolean,
    isGroupChat: Boolean,
    senderLabel: String,
    onMediaTap: (String, String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .background(
                    color = if (isFromMe) NightLifeStyle.Accent else NightLifeStyle.Surface,
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(12.dp)
        ) {
            Column {
                if (isGroupChat && !isFromMe) {
                    Text(
                        text = senderLabel,
                        color = NightLifeStyle.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                when (message.type) {
                    "image" -> {
                        val screenWidth = LocalConfiguration.current.screenWidthDp.dp
                        AsyncImage(
                            model = message.mediaUrl,
                            contentDescription = stringResource(R.string.chat_image_message_content_description),
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height((screenWidth.value * 0.4f).dp)
                                .clickable {
                                    val url = message.mediaUrl ?: return@clickable
                                    onMediaTap(url, "image")
                                }
                        )
                        if (message.text.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = message.text, color = if (isFromMe) Color.White else NightLifeStyle.TextPrimary, fontSize = 14.sp)
                        }
                    }
                    "video" -> {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(180.dp)
                                .clickable {
                                    val url = message.mediaUrl ?: return@clickable
                                    onMediaTap(url, "video")
                                },
                            factory = { viewContext ->
                                VideoView(viewContext).apply {
                                    message.mediaUrl?.let { setVideoURI(Uri.parse(it)) }
                                    seekTo(1)
                                }
                            }
                        )
                        if (message.text.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = message.text, color = if (isFromMe) Color.White else NightLifeStyle.TextPrimary, fontSize = 14.sp)
                        }
                    }
                    else -> {
                        Text(
                            text = message.text,
                            color = if (isFromMe) Color.White else NightLifeStyle.TextPrimary,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingMediaRow(
    pending: PendingMediaMessage,
    onRetry: () -> Unit,
    onMediaTap: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clickable(onClick = onMediaTap)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pending.mediaType == "video") "Video" else "Photo",
                    color = Color(0xFF1E293B)
                )
                Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                if (pending.status == "uploading") {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Button(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
            }
        }
    }
}

@Composable
private fun FullscreenMediaViewer(
    mediaUrl: String,
    mediaType: String,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismiss() })
                },
            contentAlignment = Alignment.Center
        ) {
            if (mediaType == "video") {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    factory = { viewContext ->
                        VideoView(viewContext).apply {
                            setVideoURI(Uri.parse(mediaUrl))
                            start()
                        }
                    }
                )
            } else {
                AsyncImage(
                    model = mediaUrl,
                    contentDescription = stringResource(R.string.chat_fullscreen_image_content_description),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
