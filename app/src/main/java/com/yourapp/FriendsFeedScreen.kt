package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "fix the navigation for on the home screen where it says where your friends are going it should navigate to another screen that is a friends feed screen. Do not implement yet just fix navigation"
//         → Placeholder screen for friends feed; navigation only (back to home).

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Application
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yourapp.viewmodel.ChatViewModel
import com.yourapp.viewmodel.ChatViewModelFactory
import com.yourapp.ui.theme.NightLifeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeFriendsFeedScreen(
    currentUserId: String?,
    onOpenUserProfile: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onBack: () -> Unit
) {
    val app = LocalContext.current.applicationContext as Application
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(app))
    var searchQuery by remember { mutableStateOf("") }
    val searchedUsers by viewModel.searchedUsers.collectAsState(initial = emptyList())
    val friendIds by viewModel.friendIds.collectAsState(initial = emptySet())
    val outgoingPendingRequestIds by viewModel.outgoingPendingRequestIds.collectAsState(initial = emptySet())
    val userSearchStatus by viewModel.userSearchStatus.collectAsState(initial = null)
    val pendingRequests by viewModel.pendingFriendRequests.collectAsState(initial = emptyList())

    LaunchedEffect(currentUserId) {
        viewModel.loadFriendIds(currentUserId)
        viewModel.loadOutgoingPendingRequestIds(currentUserId)
        viewModel.loadPendingFriendRequests(currentUserId)
        viewModel.searchUsers(currentUserId, "")
    }
    LaunchedEffect(searchQuery, currentUserId) {
        viewModel.searchUsers(currentUserId, searchQuery)
    }

    Column(modifier = Modifier.fillMaxSize().background(NightLifeStyle.ScreenBackground)) {
        TopAppBar(
            title = { Text("Where your friends are going", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            placeholder = { Text("Search all users by name or email") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search users") },
            singleLine = true
        )

        if (pendingRequests.isNotEmpty()) {
            Text(
                text = "Pending follow requests",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = NightLifeStyle.TextPrimary
            )
            pendingRequests.forEach { request ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(request.fromUserDisplayName, fontWeight = FontWeight.SemiBold, color = NightLifeStyle.TextPrimary)
                        if (request.fromUserEmail.isNotBlank()) {
                            Text(request.fromUserEmail, color = Color.Gray, fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                currentUserId?.let { uid -> viewModel.approveFriendRequest(uid, request) }
                            }
                        ) { Text("Approve") }
                        Button(
                            onClick = {
                                currentUserId?.let { uid -> viewModel.denyFriendRequest(uid, request) }
                            }
                        ) { Text("Deny") }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Text(
            text = "${searchedUsers.size} result${if (searchedUsers.size == 1) "" else "s"}",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            fontSize = 12.sp,
            color = Color.Gray
        )

        if (searchedUsers.isEmpty()) {
            Text(
                userSearchStatus ?: "No users found.",
                modifier = Modifier.padding(16.dp),
                fontSize = 14.sp,
                color = Color.Gray
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                items(searchedUsers, key = { it.id.toString() }) { user ->
                    val userId = user.id.toString()
                    val isFriend = friendIds.contains(userId)
                    val isRequested = outgoingPendingRequestIds.contains(userId)
                    val name = user.displayName ?: user.email.substringBefore("@")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenUserProfile(userId) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name,
                                color = NightLifeStyle.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = user.email,
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.padding(4.dp))
                        if (isFriend) {
                            Text(
                                text = "Following",
                                color = Color(0xFF16A34A),
                                fontWeight = FontWeight.Medium
                            )
                        } else if (isRequested) {
                            Button(
                                onClick = {},
                                enabled = false
                            ) {
                                Text("Requested")
                            }
                        } else {
                            Button(
                                onClick = {
                                    currentUserId?.let { uid ->
                                        viewModel.addFriend(uid, userId)
                                    }
                                }
                            ) {
                                Text("Add")
                            }
                        }
                    }
                }
            }
        }
    }
}
