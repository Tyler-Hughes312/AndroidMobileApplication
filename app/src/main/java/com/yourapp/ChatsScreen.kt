package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "there is an existing homeScreen kt and mainActivity should use it instead of the xml in layout"
//         → Added imports, Material3 APIs (TopAppBar, Card, Scaffold, FAB), and fixed icons so MainActivity can use NightLifeHomeScreen.
// Prompt: "no instead of the xml make the homescreen kotlin the home page" → Home screen is this Compose screen (not activity_home.xml).
// Prompt: "backend and MVVM for the chats is built out" → Wired ChatViewModel, loadThreads, thread list, onOpenChat, FAB onStartNewChat.
// Prompt: "+ button on chat page should allow search friends to make new chat; allow group chats; search bar to search chats; connect to existing MVVM"
//         → Search bar filters threads; FAB opens New Chat sheet with friend search and multi-select; 1:1 or group via createThread/createGroupThread; lastCreatedThreadId opens new chat.

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yourapp.model.Friend
import com.yourapp.model.User
import com.yourapp.viewmodel.ChatThreadWithOther
import com.yourapp.viewmodel.ChatViewModel
import com.yourapp.viewmodel.ChatViewModelFactory
import androidx.compose.ui.graphics.Color
import com.yourapp.ui.theme.NightLifeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeChatScreen(
    currentUserId: String?,
    mockFriends: List<Friend>,
    friendsForNewChat: List<User>,
    currentPage: Int = 1,
    onOpenChat: (Long) -> Unit = {},
    onOpenUserProfile: (String) -> Unit = {},
    onStartNewChat: () -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val androidApplication = LocalContext.current.applicationContext as Application
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(androidApplication))
    val threads by viewModel.threads.collectAsState(initial = emptyList())
    val lastCreatedThreadId by viewModel.lastCreatedThreadId.collectAsState(initial = null)

    var chatSearchQuery by remember { mutableStateOf("") }
    var showNewChatSheet by remember { mutableStateOf(false) }

    LaunchedEffect(currentUserId) {
        if (!currentUserId.isNullOrBlank()) viewModel.loadThreads(currentUserId)
    }

    LaunchedEffect(lastCreatedThreadId) {
        lastCreatedThreadId?.let { id ->
            onOpenChat(id)
            viewModel.clearLastCreatedThreadId()
            showNewChatSheet = false
        }
    }

    val filteredThreads = remember(threads, chatSearchQuery) {
        val normalizedChatSearchQuery = chatSearchQuery.trim().lowercase()
        if (normalizedChatSearchQuery.isEmpty()) threads
        else threads.filter { item ->
            when {
                item.otherParticipants.size == 1 -> {
                    val name = item.otherParticipants[0].displayName ?: item.otherParticipants[0].email
                    name.lowercase().contains(normalizedChatSearchQuery)
                }
                else -> "group".contains(normalizedChatSearchQuery) || item.otherParticipants.any { otherParticipant ->
                    (otherParticipant.displayName ?: otherParticipant.email).lowercase()
                        .contains(normalizedChatSearchQuery)
                }
            }
        }
    }

    var selectedTab by remember { mutableStateOf(1) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.brand_name), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = NightLifeStyle.TextPrimary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.action_settings), tint = NightLifeStyle.TextSecondary)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewChatSheet = true },
                containerColor = NightLifeStyle.Accent,
                contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.chat_new_content_description))
            }
        },
        bottomBar = {
            BottomAppBar(containerColor = NightLifeStyle.Surface) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateToHome) {
                        Icon(Icons.Filled.Home, contentDescription = stringResource(R.string.nav_home), tint = if (currentPage == 0) NightLifeStyle.Cyan else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToChats) {
                        Icon(Icons.Filled.Email, contentDescription = stringResource(R.string.nav_chats), tint = if (selectedTab == 1) NightLifeStyle.Cyan else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(Icons.Filled.Place, contentDescription = stringResource(R.string.nav_map), tint = if (currentPage == 2) NightLifeStyle.Cyan else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToStore) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = stringResource(R.string.nav_store), tint = if (currentPage == 3) NightLifeStyle.Cyan else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Filled.Person, contentDescription = stringResource(R.string.nav_profile), tint = if (currentPage == 4) NightLifeStyle.Cyan else NightLifeStyle.NavInactive)
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NightLifeStyle.ScreenBackground)
        ) {
            Text(
                "Chats",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = NightLifeStyle.TextPrimary,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
            )
            OutlinedTextField(
                value = chatSearchQuery,
                onValueChange = { chatSearchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.chat_search_placeholder)) },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = NightLifeStyle.Cyan)
                },
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NightLifeStyle.ElevatedSurface,
                    unfocusedContainerColor = NightLifeStyle.ElevatedSurface,
                    disabledContainerColor = NightLifeStyle.ElevatedSurface,
                    focusedBorderColor = NightLifeStyle.Cyan,
                    unfocusedBorderColor = NightLifeStyle.MutedSurface,
                    focusedTextColor = NightLifeStyle.TextPrimary,
                    unfocusedTextColor = NightLifeStyle.TextPrimary,
                    focusedPlaceholderColor = NightLifeStyle.TextSecondary,
                    unfocusedPlaceholderColor = NightLifeStyle.TextSecondary
                ),
                singleLine = true
            )
            if (filteredThreads.isEmpty()) {
                Text(
                    if (threads.isEmpty()) stringResource(R.string.chat_no_threads)
                    else stringResource(R.string.chat_no_search_results),
                    fontSize = 14.sp,
                    color = NightLifeStyle.TextSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    items(filteredThreads, key = { it.thread.id }) { item ->
                        ChatThreadRow(
                            item = item,
                            onClick = {
                                currentUserId?.takeIf { it.isNotBlank() }?.let { resolvedCurrentUserId ->
                                    viewModel.openThreadForUser(item.thread.id, resolvedCurrentUserId)
                                }
                                onOpenChat(item.thread.id)
                            },
                            onOpenUserProfile = onOpenUserProfile
                        )
                    }
                }
            }
        }
    }

    if (showNewChatSheet) {
        NewChatSheet(
            friends = friendsForNewChat,
            currentUserId = currentUserId,
            viewModel = viewModel,
            onDismiss = { showNewChatSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatSheet(
    friends: List<User>,
    currentUserId: String?,
    viewModel: ChatViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var friendSearchQuery by remember { mutableStateOf("") }
    val searchedUsers by viewModel.searchedUsers.collectAsState(initial = emptyList())
    val friendIds by viewModel.friendIds.collectAsState(initial = emptySet())
    val selectedFriends = remember { mutableStateListOf<User>() }

    LaunchedEffect(currentUserId) {
        currentUserId?.let { signedInUserId ->
            viewModel.loadFriendIds(signedInUserId)
            viewModel.searchUsersForChat(signedInUserId, "")
        }
    }
    LaunchedEffect(friendSearchQuery, currentUserId) {
        currentUserId?.let { signedInUserId ->
            viewModel.searchUsersForChat(signedInUserId, friendSearchQuery)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NightLifeStyle.Surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                "New chat",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = NightLifeStyle.TextPrimary,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            OutlinedTextField(
                value = friendSearchQuery,
                onValueChange = { friendSearchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.chat_friends_search_placeholder)) },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = NightLifeStyle.Cyan)
                },
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NightLifeStyle.ElevatedSurface,
                    unfocusedContainerColor = NightLifeStyle.ElevatedSurface,
                    disabledContainerColor = NightLifeStyle.ElevatedSurface,
                    focusedBorderColor = NightLifeStyle.Cyan,
                    unfocusedBorderColor = NightLifeStyle.MutedSurface,
                    focusedTextColor = NightLifeStyle.TextPrimary,
                    unfocusedTextColor = NightLifeStyle.TextPrimary,
                    focusedPlaceholderColor = NightLifeStyle.TextSecondary,
                    unfocusedPlaceholderColor = NightLifeStyle.TextSecondary
                ),
                singleLine = true
            )
            LazyColumn(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(searchedUsers.size) { searchedUserIndex ->
                    val user = searchedUsers[searchedUserIndex]
                    val name = user.displayName ?: user.email.substringBefore("@")
                    val isSelected = user in selectedFriends
                    val isFriend = friendIds.contains(user.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isSelected) selectedFriends.remove(user)
                                else selectedFriends.add(user)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = name,
                            modifier = Modifier.weight(1f),
                            fontSize = 16.sp,
                            color = NightLifeStyle.TextPrimary
                        )
                        if (!isFriend) {
                            currentUserId?.let { signedInUserId ->
                                Text(
                                    text = stringResource(R.string.action_add),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .clickable { viewModel.addFriend(signedInUserId, user.id) },
                                    color = NightLifeStyle.Cyan,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Text(
                            text = if (isSelected) "✓" else "",
                            fontSize = 14.sp,
                            color = NightLifeStyle.Cyan
                        )
                    }
                }
            }
            val count = selectedFriends.size
            when {
                count == 0 -> Text(
                    stringResource(R.string.chat_select_friend_hint),
                    fontSize = 12.sp,
                    color = NightLifeStyle.TextSecondary,
                    modifier = Modifier.padding(top = 8.dp)
                )
                count == 1 -> Button(
                    onClick = {
                        currentUserId?.let { signedInUserId ->
                            viewModel.createThread(signedInUserId, selectedFriends.first().id)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.chat_start_direct)) }
                else -> Button(
                    onClick = {
                        currentUserId?.let { signedInUserId ->
                            viewModel.createGroupThread(signedInUserId, selectedFriends.map { it.id })
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.chat_create_group, count)) }
            }
        }
    }
}

@Composable
private fun ChatThreadRow(
    item: ChatThreadWithOther,
    onClick: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val profileUserId = if (item.otherParticipants.size == 1) {
        item.otherParticipants[0].id
    } else {
        null
    }
    val displayName = when {
        item.otherParticipants.isEmpty() -> stringResource(R.string.chat_unknown_user)
        item.otherParticipants.size == 1 -> {
            val otherParticipant = item.otherParticipants[0]
            otherParticipant.displayName ?: otherParticipant.email.substringBefore("@")
        }
        else -> stringResource(R.string.chat_group_title, item.otherParticipants.size)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val background = when {
            item.isNewForCurrentUser -> NightLifeStyle.AccentDeep.copy(alpha = 0.65f)
            item.unreadCount > 0 -> NightLifeStyle.CardSurface
            else -> NightLifeStyle.ElevatedSurface
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = background
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = displayName,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                color = NightLifeStyle.TextPrimary,
                modifier = if (profileUserId != null) {
                    Modifier.clickable { onOpenUserProfile(profileUserId) }
                } else {
                    Modifier
                }
            )
            val preview = when (item.lastMessageType) {
                "image" -> "Photo"
                "video" -> "Video"
                else -> item.lastMessagePreview.ifBlank { "Tap to open" }
            }
            Text(text = preview, fontSize = 12.sp, color = NightLifeStyle.TextSecondary)
            if (item.isNewForCurrentUser || item.unreadCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    val badgeText = if (item.isNewForCurrentUser) "NEW" else "${item.unreadCount} unread"
                    val badgeColor = if (item.isNewForCurrentUser) NightLifeStyle.Accent else NightLifeStyle.Cyan
                    Box(
                        modifier = Modifier
                            .background(badgeColor, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(text = badgeText, color = Color.White, fontSize = 11.sp)
                    }
                }
            }
            }
        }
    }
}
