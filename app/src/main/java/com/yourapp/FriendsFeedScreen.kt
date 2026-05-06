package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "fix the navigation for on the home screen where it says where your friends are going it should navigate to another screen that is a friends feed screen. Do not implement yet just fix navigation"
//         → Placeholder screen for friends feed; navigation only (back to home).

// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Replaced friends feed labels/status text with string resources and simplified repeated row/section presentation.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Application
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.User
import com.yourapp.viewmodel.ChatViewModel
import com.yourapp.viewmodel.ChatViewModelFactory
import com.yourapp.ui.theme.NightLifeStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private data class FriendGoingItem(
    val user: User,
    val venueId: String,
    val venueName: String,
    val createdAt: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeFriendsFeedScreen(
    currentUserId: String?,
    onOpenUserProfile: (String) -> Unit = {},
    onOpenBarDetails: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onBack: () -> Unit
) {
    val androidApplication = LocalContext.current.applicationContext as Application
    val nightlifeApp = LocalContext.current.applicationContext as? NightlifeApplication
    val appData = LocalAppData.current
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(androidApplication))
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

    val friendsGoing by produceState(
        initialValue = emptyList<FriendGoingItem>(),
        appData.friends,
        friendIds,
        currentUserId,
        appData.currentUserTonightVenueId
    ) {
        value = withContext(Dispatchers.IO) {
            val repository = nightlifeApp?.goingRepository ?: return@withContext emptyList()
            val friendCandidates = appData.friends.filter { friendIds.contains(it.id.toString()) }
            friendCandidates.mapNotNull { friend ->
                val latest = repository.getCurrentNightByAnyUserId(friend.id.toString()) ?: return@mapNotNull null
                val cityCacheVenueName = nightlifeApp.venueCacheRepository.getVenueById(latest.venueId)?.name
                val activityVenueName = nightlifeApp.activityRepository.getLatestVenueNameByVenueId(latest.venueId)
                val venueName = resolveFriendCheckinVenueName(
                    appVenueName = appData.venues.firstOrNull { it.id == latest.venueId }?.name,
                    repositoryVenueName = nightlifeApp.venueRepository.getById(latest.venueId)?.name ?: cityCacheVenueName,
                    checkinVenueName = latest.venueName ?: activityVenueName
                )
                FriendGoingItem(friend, latest.venueId, venueName, latest.createdAt)
            }.sortedByDescending { it.createdAt }
        }
    }
    val yourTonightVenueName by produceState(
        initialValue = appData.venues.firstOrNull { it.id == appData.currentUserTonightVenueId }?.name,
        appData.currentUserTonightVenueId,
        appData.venues
    ) {
        val venueId = appData.currentUserTonightVenueId
        value = if (venueId == null) null
        else appData.venues.firstOrNull { it.id == venueId }?.name
            ?: withContext(Dispatchers.IO) { nightlifeApp?.venueRepository?.getById(venueId)?.name }
    }

    Column(modifier = Modifier.fillMaxSize().background(NightLifeStyle.ScreenBackground)) {
        TopAppBar(
            title = {
                Text(
                    stringResource(R.string.friends_feed_title),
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
                        tint = NightLifeStyle.TextSecondary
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

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            placeholder = { Text(stringResource(R.string.friends_feed_search_placeholder)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.friends_feed_search_content_description)) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = NightLifeStyle.ElevatedSurface,
                unfocusedContainerColor = NightLifeStyle.ElevatedSurface,
                focusedBorderColor = NightLifeStyle.Cyan,
                unfocusedBorderColor = NightLifeStyle.MutedSurface,
                focusedTextColor = NightLifeStyle.TextPrimary,
                unfocusedTextColor = NightLifeStyle.TextPrimary,
                focusedPlaceholderColor = NightLifeStyle.TextSecondary,
                unfocusedPlaceholderColor = NightLifeStyle.TextSecondary,
                focusedLeadingIconColor = NightLifeStyle.Cyan,
                unfocusedLeadingIconColor = NightLifeStyle.TextSecondary
            )
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.friends_feed_recent_check_ins),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NightLifeStyle.TextPrimary
                )
                if (!yourTonightVenueName.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.friends_feed_user_going_format, yourTonightVenueName ?: ""),
                        modifier = Modifier.padding(top = 8.dp),
                        fontSize = 13.sp,
                        color = NightLifeStyle.Accent
                    )
                }
                if (friendsGoing.isEmpty()) {
                    Text(
                        text = stringResource(R.string.friends_feed_no_checkins),
                        modifier = Modifier.padding(top = 8.dp),
                        fontSize = 13.sp,
                        color = NightLifeStyle.TextSecondary
                    )
                } else {
                    val nearbyVenueLabel = stringResource(R.string.friends_feed_nearby_venue)
                    friendsGoing.take(8).forEach { item ->
                        val displayName = item.user.displayName ?: item.user.email.substringBefore("@")
                        val venueLabel = item.venueName.ifBlank { nearbyVenueLabel }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenBarDetails(item.venueId) }
                                .padding(top = 10.dp)
                                .background(NightLifeStyle.Surface, RoundedCornerShape(14.dp))
                                .border(
                                    width = 1.dp,
                                    color = NightLifeStyle.MutedSurface,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.friends_feed_friend_going_format,
                                        displayName,
                                        venueLabel
                                    ),
                                    color = NightLifeStyle.TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = timeAgoLabel(item.createdAt),
                                    color = NightLifeStyle.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (pendingRequests.isNotEmpty()) {
            Text(
                text = stringResource(R.string.friends_feed_pending_requests),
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
                            Text(request.fromUserEmail, color = NightLifeStyle.TextSecondary, fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                currentUserId?.let { signedInUserId ->
                                    viewModel.approveFriendRequest(signedInUserId, request)
                                }
                            }
                        ) { Text(stringResource(R.string.action_approve)) }
                        Button(
                            onClick = {
                                currentUserId?.let { signedInUserId ->
                                    viewModel.denyFriendRequest(signedInUserId, request)
                                }
                            }
                        ) { Text(stringResource(R.string.action_deny)) }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Text(
                text = stringResource(R.string.friends_feed_recommended_title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = NightLifeStyle.TextPrimary
            )
            Text(
                text = stringResource(R.string.friends_feed_recommended_subtitle),
                modifier = Modifier.padding(top = 2.dp),
                fontSize = 12.sp,
                color = NightLifeStyle.TextSecondary
            )
            Text(
                text = stringResource(
                    R.string.friends_feed_results_count,
                    searchedUsers.size,
                    if (searchedUsers.size == 1) "" else "s"
                ),
                modifier = Modifier.padding(top = 8.dp),
                fontSize = 12.sp,
                color = NightLifeStyle.Cyan
            )
        }

        if (searchedUsers.isEmpty()) {
            Text(
                userSearchStatus ?: stringResource(R.string.friends_feed_no_users_found),
                modifier = Modifier.padding(16.dp),
                fontSize = 14.sp,
                color = NightLifeStyle.TextSecondary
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
                                color = NightLifeStyle.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.padding(4.dp))
                        if (isFriend) {
                            Text(
                                text = stringResource(R.string.friends_feed_following),
                                color = Color(0xFF16A34A),
                                fontWeight = FontWeight.Medium
                            )
                        } else if (isRequested) {
                            Button(
                                onClick = {},
                                enabled = false
                            ) {
                                Text(stringResource(R.string.friends_feed_requested))
                            }
                        } else {
                            Button(
                                onClick = {
                                    currentUserId?.let { signedInUserId ->
                                        viewModel.addFriend(signedInUserId, userId)
                                    }
                                }
                            ) {
                                Text(stringResource(R.string.action_add))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun timeAgoLabel(createdAt: Long): String {
    val diff = (System.currentTimeMillis() - createdAt).coerceAtLeast(0L)
    val mins = TimeUnit.MILLISECONDS.toMinutes(diff)
    return when {
        mins < 1 -> stringResource(R.string.friends_feed_time_just_now)
        mins < 60 -> stringResource(R.string.friends_feed_time_minutes_ago, mins)
        mins < 24 * 60 -> stringResource(R.string.friends_feed_time_hours_ago, mins / 60)
        else -> stringResource(R.string.friends_feed_time_days_ago, mins / (24 * 60))
    }
}

internal fun resolveFriendCheckinVenueName(
    appVenueName: String?,
    repositoryVenueName: String?,
    checkinVenueName: String?
): String {
    return appVenueName?.takeIf { it.isNotBlank() }
        ?: repositoryVenueName?.takeIf { it.isNotBlank() }
        ?: checkinVenueName?.takeIf { it.isNotBlank() }
        ?: ""
}
