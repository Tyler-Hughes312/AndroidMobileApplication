package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "there is an existing homeScreen kt and mainActivity should use it instead of the xml in layout"
//         → Added imports, Material3 APIs (TopAppBar, Card, Scaffold, FAB), and fixed icons so MainActivity can use NightLifeHomeScreen.
// Prompt: "no instead of the xml make the homescreen kotlin the home page" → Home screen is this Compose screen (not activity_home.xml).
// Prompt: "profile backend plan" → Profile UI now reads ProfileViewModel state and exposes callbacks for followers/following/post-detail navigation.
// Prompt (Agent 6, PROFILE_PAGE_BACKEND_PLAN.md):
//   MainActivity profile tab wiring passes profileUserId + callbacks and renders sub-screens (followers/following/post detail),
//   so this file provides profile, followers, following, and post detail composables with back-compatible navigation callbacks.
// Prompt excerpt recorded (PROFILE_PAGE_BACKEND_PLAN.md Agent 5):
//   - Get ProfileViewModel via ProfileViewModelFactory(application) and call loadProfile(profileUserId) in LaunchedEffect.
//   - Render header, stats, followers/following list views, 3-column posts grid, and post detail with clearPostDetail on back.

// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Reused profile/post string resources, shared styling helpers, and constants for profile limits and display states.

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.Friend
import androidx.compose.runtime.produceState
import com.yourapp.model.Venue
import com.yourapp.viewmodel.ChatViewModel
import com.yourapp.viewmodel.ChatViewModelFactory
import com.yourapp.viewmodel.ProfileViewModel
import com.yourapp.viewmodel.ProfileViewModelFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.yourapp.ui.theme.NightLifeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfileScreen(
    mockFriends: List<Friend> = emptyList(),
    profileUserId: String?,
    currentUserId: String? = null,
    profileRefreshKey: Int = 0,
    currentPage: Int = 4,
    onOpenFollowers: () -> Unit = {},
    onOpenFollowing: () -> Unit = {},
    onOpenPostDetail: (Long) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenBarDetails: (String) -> Unit = {}
) {
    val nightlifeApplication = LocalContext.current.applicationContext as NightlifeApplication
    val appData = LocalAppData.current
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(nightlifeApplication))
    val chatViewModel: ChatViewModel = viewModel(factory = ChatViewModelFactory(nightlifeApplication))
    val profileUser = viewModel.profileUser.collectAsState(initial = null).value
    val posts = viewModel.postsWithCover.collectAsState(initial = emptyList()).value
    val postCount = viewModel.postCount.collectAsState(initial = 0).value
    val followerCount = viewModel.followerCount.collectAsState(initial = 0).value
    val followingCount = viewModel.followingCount.collectAsState(initial = 0).value
    val canViewPrivateContent = viewModel.canViewPrivateContent.collectAsState(initial = true).value
    val isViewingOwnProfile = viewModel.isViewingOwnProfile.collectAsState(initial = false).value
    val isFollowingProfile = viewModel.isFollowingProfile.collectAsState(initial = false).value
    val hasPendingFollowRequest = viewModel.hasPendingFollowRequest.collectAsState(initial = false).value
    val followActionInProgress = viewModel.followActionInProgress.collectAsState(initial = false).value
    val pendingRequests = chatViewModel.pendingFriendRequests.collectAsState(initial = emptyList()).value
    var shouldLoadDeferredSections by remember(profileUserId, currentUserId) { mutableStateOf(false) }
    val isHeaderLoading = profileUser == null
    val showProfileDetails = !isHeaderLoading && shouldLoadDeferredSections
    val activeVenue by produceState<Venue?>(
        initialValue = null,
        profileUserId,
        profileUser?.id,
        currentUserId,
        appData.venues,
        appData.currentUserTonightVenueId,
        profileRefreshKey
    ) {
        value = withContext(Dispatchers.IO) {
            if (profileUserId.isNullOrBlank()) null
            else {
                val lookupUserIds = buildProfileVenueLookupUserIds(
                    profileUserId = profileUserId,
                    currentUserId = currentUserId,
                    resolvedProfileLocalUserId = profileUser?.id
                )
                val ownTonightVenueId = if (lookupUserIds.firstOrNull() == currentUserId) {
                    appData.currentUserTonightVenueId
                } else {
                    null
                }
                val activeGoing = if (ownTonightVenueId != null) {
                    null
                } else {
                    var resolvedGoing: com.yourapp.model.Going? = null
                    lookupUserIds.forEach { candidateUserId ->
                        if (resolvedGoing == null) {
                            resolvedGoing =
                                nightlifeApplication.goingRepository.getCurrentNightByAnyUserId(candidateUserId)
                        }
                    }
                    resolvedGoing
                }
                val targetVenueId = ownTonightVenueId ?: activeGoing?.venueId
                appData.venues.firstOrNull { it.id == targetVenueId }
                    ?: targetVenueId?.let { venueId -> nightlifeApplication.venueRepository.getById(venueId) }
                    ?: targetVenueId?.let { venueId -> nightlifeApplication.venueCacheRepository.getVenueById(venueId) }
                    ?: targetVenueId?.let { venueId ->
                        nightlifeApplication.activityRepository.getLatestVenueNameByVenueId(venueId)?.let { venueName ->
                            com.yourapp.model.Venue(
                                id = venueId,
                                name = venueName,
                                latitude = 0.0,
                                longitude = 0.0,
                                address = null,
                                rating = null,
                                userRatingCount = null,
                                type = "Bar",
                                types = null,
                                lastUpdated = System.currentTimeMillis()
                            )
                        }
                    }
                    ?: activeGoing?.let { going ->
                        com.yourapp.model.Venue(
                            id = going.venueId,
                            name = going.venueName?.takeIf { it.isNotBlank() } ?: VenueDefaults.UNKNOWN_VENUE_NAME,
                            latitude = 0.0,
                            longitude = 0.0,
                            address = null,
                            rating = null,
                            userRatingCount = null,
                            type = "Bar",
                            types = null,
                            lastUpdated = going.createdAt
                        )
                    }
            }
        }
    }
    val scope = rememberCoroutineScope()

    var showAddPostSheet by remember { mutableStateOf(false) }
    val canCreatePost = !currentUserId.isNullOrBlank() && currentUserId == profileUserId

    LaunchedEffect(profileUserId, currentUserId, profileRefreshKey) {
        if (!profileUserId.isNullOrBlank()) {
            viewModel.loadProfile(
                profileUserId,
                viewerUserId = resolveProfileViewerId(currentUserId)
            )
        }
    }
    LaunchedEffect(profileUserId, currentUserId, profileRefreshKey) {
        shouldLoadDeferredSections = false
        delay(120)
        shouldLoadDeferredSections = true
    }
    LaunchedEffect(currentUserId, profileUserId, shouldLoadDeferredSections) {
        if (shouldLoadDeferredSections && !currentUserId.isNullOrBlank() && currentUserId == profileUserId) {
            chatViewModel.loadPendingFriendRequests(currentUserId)
        }
    }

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
            if (canCreatePost) {
                FloatingActionButton(
                    onClick = { showAddPostSheet = true },
                    containerColor = NightLifeStyle.Accent,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.profile_add_post_content_description))
                }
            }
        },

        bottomBar = {
            BottomAppBar(
                containerColor = NightLifeStyle.Surface
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    IconButton(onClick = onNavigateToHome) {
                        Icon(
                            Icons.Filled.Home,
                            contentDescription = stringResource(R.string.nav_home),
                            tint = if (currentPage == 0) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToChats ) {
                        Icon(
                            Icons.Filled.Email,
                            contentDescription = stringResource(R.string.nav_chats),
                            tint = if (currentPage == 1) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToMap) {
                        Icon(
                            imageVector = Icons.Filled.Place,
                            contentDescription = stringResource(R.string.nav_map),
                            tint = if (currentPage == 2) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToStore) {
                        Icon(
                            Icons.Filled.ShoppingCart,
                            contentDescription = stringResource(R.string.nav_store),
                            tint = if (currentPage == 3) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToProfile) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = stringResource(R.string.nav_profile),
                            tint = if (currentPage == 4) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                }
            }
        }

    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NightLifeStyle.ScreenBackground)
        ) {
            item {
                Column(modifier = Modifier.padding(24.dp)) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(NightLifeStyle.ElevatedSurface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!profileUser?.avatarUrl.isNullOrBlank()) {
                            BackendPhoto(
                                source = profileUser?.avatarUrl,
                                contentDescription = stringResource(R.string.profile_photo_content_description),
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = (profileUser?.displayName?.firstOrNull()?.uppercase()
                                    ?: stringResource(R.string.profile_default_initial)),
                                color = NightLifeStyle.CyanSoft,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val displayName = profileUser?.displayName
                        ?: profileUser?.email?.substringBefore("@")
                        ?: stringResource(R.string.profile_default_title)
                    val subtitle = if (profileUserId != null && profileUserId == currentUserId) {
                        stringResource(R.string.profile_own_subtitle)
                    } else {
                        stringResource(R.string.profile_other_subtitle)
                    }
                    Text(
                        text = displayName,
                        color = NightLifeStyle.TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        color = NightLifeStyle.TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    if (isHeaderLoading) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(14.dp)
                                .background(NightLifeStyle.MutedSurface, RoundedCornerShape(7.dp))
                        )
                    }
                    profileUser?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                        Text(
                            text = bio,
                            color = NightLifeStyle.TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    if (!currentUserId.isNullOrBlank() && !profileUserId.isNullOrBlank() && !isViewingOwnProfile) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val followButtonLabel = when {
                            followActionInProgress -> stringResource(R.string.profile_please_wait)
                            isFollowingProfile -> stringResource(R.string.profile_unfollow)
                            hasPendingFollowRequest -> stringResource(R.string.profile_cancel_request)
                            else -> stringResource(R.string.profile_follow)
                        }
                        Button(
                            onClick = {
                                if (isFollowingProfile || hasPendingFollowRequest) {
                                    viewModel.unfollowProfile(
                                        profileUserId = profileUserId,
                                        viewerUserId = currentUserId
                                    )
                                } else {
                                    viewModel.followProfile(
                                        profileUserId = profileUserId,
                                        viewerUserId = currentUserId
                                    )
                                }
                            },
                            enabled = !followActionInProgress
                        ) {
                            Text(followButtonLabel)
                        }
                    }
                }
            }
            item {
                AnimatedVisibility(
                    visible = showProfileDetails,
                    enter = fadeIn(animationSpec = tween(200)) + expandVertically(animationSpec = tween(220))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = postCount.toString(), fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary)
                            Text(text = stringResource(R.string.profile_posts_title), color = NightLifeStyle.TextSecondary, fontSize = 12.sp)
                        }
                        Button(onClick = onOpenFollowers) {
                            Text(stringResource(R.string.profile_followers_count_format, followerCount))
                        }
                        Button(onClick = onOpenFollowing) {
                            Text(stringResource(R.string.profile_following_count_format, followingCount))
                        }
                    }
                }
                if (!showProfileDetails) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .background(NightLifeStyle.MutedSurface, RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }
            }
            if (showProfileDetails && !currentUserId.isNullOrBlank() && currentUserId == profileUserId) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .background(NightLifeStyle.ElevatedSurface, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.profile_follow_requests_title),
                            color = NightLifeStyle.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (pendingRequests.isEmpty()) {
                            Text(
                                text = stringResource(R.string.profile_no_pending_follow_requests),
                                color = NightLifeStyle.TextSecondary,
                                fontSize = 13.sp
                            )
                        } else {
                            pendingRequests.forEach { request ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = request.fromUserDisplayName,
                                            color = NightLifeStyle.TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (request.fromUserEmail.isNotBlank()) {
                                            Text(
                                                text = request.fromUserEmail,
                                                color = NightLifeStyle.TextSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(onClick = {
                                            chatViewModel.approveFriendRequest(currentUserId, request)
                                        }) { Text(stringResource(R.string.action_approve)) }
                                        Button(onClick = {
                                            chatViewModel.denyFriendRequest(currentUserId, request)
                                        }) { Text(stringResource(R.string.action_deny)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (showProfileDetails && canViewPrivateContent) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .background(NightLifeStyle.CardSurface, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.profile_where_they_are_going),
                            color = NightLifeStyle.CyanSoft,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (activeVenue == null) {
                            Text(
                                text = stringResource(R.string.profile_no_spots_selected),
                                color = NightLifeStyle.TextSecondary,
                                fontSize = 13.sp
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeVenue!!.name,
                                        color = NightLifeStyle.TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = activeVenue!!.address ?: stringResource(R.string.bar_details_address_unavailable),
                                        color = NightLifeStyle.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                Button(onClick = { onOpenBarDetails(activeVenue!!.id) }) {
                                    Text(stringResource(R.string.action_open))
                                }
                            }
                        }
                    }
                }
                item {
                    Text(
                        text = stringResource(R.string.profile_posts_title),
                        color = NightLifeStyle.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp)
                    )
                }
                if (posts.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.profile_no_posts),
                            color = NightLifeStyle.TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    items(posts.chunked(3)) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { postWithCover ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .background(NightLifeStyle.MutedSurface, RoundedCornerShape(8.dp))
                                        .clickable { onOpenPostDetail(postWithCover.post.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    BackendPhoto(
                                        source = postWithCover.coverPhotoUrl,
                                        contentDescription = stringResource(R.string.profile_post_cover_content_description),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                            }
                            repeat(3 - row.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else if (profileUser?.isPrivate == true) {
                item {
                    Text(
                        text = stringResource(R.string.profile_private_requires_follow),
                        color = NightLifeStyle.TextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                    )
                }
            }
        }
    }

    if (showAddPostSheet && canCreatePost && !currentUserId.isNullOrBlank()) {
        AddPostSheet(
            venues = appData.venues,
            onDismiss = { showAddPostSheet = false },
            onSubmit = { caption, selectedImageUris, taggedVenue ->
                scope.launch {
                    Log.d(
                        "NightLifeProfileScreen",
                        "Submitting post (photoCount=${selectedImageUris.size}, captionLength=${caption.length})"
                    )
                    val storedPaths = selectedImageUris.mapNotNull { imageUri ->
                        uploadPhotoToFirebaseStorage(
                            context = nightlifeApplication,
                            sourceUri = imageUri,
                            userId = currentUserId ?: ""
                        )
                    }
                    viewModel.createPost(
                        profileUserId = currentUserId,
                        caption = caption,
                        taggedVenueId = taggedVenue?.id,
                        taggedVenueName = taggedVenue?.name,
                        storedImagePaths = storedPaths
                    ) { created ->
                        Log.d(
                            "NightLifeProfileScreen",
                            "createPost completion result=$created"
                        )
                        if (created) showAddPostSheet = false
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfileFollowersScreen(
    profileUserId: String?,
    currentPage: Int = 4,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val androidApplication = LocalContext.current.applicationContext as Application
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(androidApplication))
    val followers = viewModel.followers.collectAsState(initial = emptyList()).value
    LaunchedEffect(profileUserId) {
        if (!profileUserId.isNullOrBlank()) viewModel.loadProfile(profileUserId)
    }
    ProfileUsersListScaffold(
        title = stringResource(R.string.nav_profile_followers),
        users = followers,
        currentPage = currentPage,
        onBack = onBack,
        onOpenUserProfile = onOpenUserProfile,
        onNavigateToHome = onNavigateToHome,
        onNavigateToChats = onNavigateToChats,
        onNavigateToMap = onNavigateToMap,
        onNavigateToStore = onNavigateToStore,
        onNavigateToProfile = onNavigateToProfile,
        onOpenSettings = onOpenSettings
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfileFollowingScreen(
    profileUserId: String?,
    currentPage: Int = 4,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val androidApplication = LocalContext.current.applicationContext as Application
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(androidApplication))
    val following = viewModel.following.collectAsState(initial = emptyList()).value
    LaunchedEffect(profileUserId) {
        if (!profileUserId.isNullOrBlank()) viewModel.loadProfile(profileUserId)
    }
    ProfileUsersListScaffold(
        title = stringResource(R.string.nav_profile_following),
        users = following,
        currentPage = currentPage,
        onBack = onBack,
        onOpenUserProfile = onOpenUserProfile,
        onNavigateToHome = onNavigateToHome,
        onNavigateToChats = onNavigateToChats,
        onNavigateToMap = onNavigateToMap,
        onNavigateToStore = onNavigateToStore,
        onNavigateToProfile = onNavigateToProfile,
        onOpenSettings = onOpenSettings
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfilePostDetailScreen(
    profileUserId: String?,
    currentUserId: String?,
    postId: Long,
    currentPage: Int = 4,
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val androidApplication = LocalContext.current.applicationContext as Application
    val appData = LocalAppData.current
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(androidApplication))
    val profileUser = viewModel.profileUser.collectAsState(initial = null).value
    val postsWithCover = viewModel.postsWithCover.collectAsState(initial = emptyList()).value
    val inlineCommentInput = remember { mutableStateMapOf<Long, String>() }
    val postDetailScope = rememberCoroutineScope()
    LaunchedEffect(profileUserId, currentUserId) {
        if (!profileUserId.isNullOrBlank()) {
            viewModel.loadProfile(
                profileUserId,
                viewerUserId = resolveProfileViewerId(currentUserId)
            )
        }
    }
    val selectedIndex = postsWithCover.indexOfFirst { it.post.id == postId }.coerceAtLeast(0)
    val activeUserId = FirebaseAuth.getInstance().currentUser?.uid ?: currentUserId
    val activeDisplayName = appData.currentUser?.displayName
        ?: appData.currentUser?.email?.substringBefore("@")
        ?: stringResource(R.string.profile_nightlife_user)
    val orderedFeed = if (postsWithCover.isNotEmpty() && selectedIndex in postsWithCover.indices) {
        postsWithCover.drop(selectedIndex) + postsWithCover.take(selectedIndex)
    } else {
        postsWithCover
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile_posts_title), color = NightLifeStyle.TextPrimary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                navigationIcon = {
                    Button(onClick = onBack) {
                        Text(stringResource(R.string.action_back), color = Color.White)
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
                }
            )
        },
        bottomBar = {
            ProfileBottomBar(
                currentPage = currentPage,
                onNavigateToHome = onNavigateToHome,
                onNavigateToChats = onNavigateToChats,
                onNavigateToMap = onNavigateToMap,
                onNavigateToStore = onNavigateToStore,
                onNavigateToProfile = onNavigateToProfile
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NightLifeStyle.ScreenBackground)
        ) {
            if (orderedFeed.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.profile_no_posts),
                        color = NightLifeStyle.TextSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(orderedFeed, key = { it.post.id }) { postWithCover ->
                    val post = postWithCover.post
                    var commentsForPost by remember(post.id) { mutableStateOf<List<PostCommentUi>>(emptyList()) }
                    var likedByCurrentUser by remember(post.id, activeUserId) { mutableStateOf(false) }
                    var likeCount by remember(post.id) { mutableStateOf(0) }
                    var isSubmittingComment by remember(post.id) { mutableStateOf(false) }
                    var isDeletingPost by remember(post.id) { mutableStateOf(false) }
                    val canDeletePost = !currentUserId.isNullOrBlank() && post.userId == currentUserId

                    LaunchedEffect(post.id, activeUserId) {
                        val loaded = withContext(Dispatchers.IO) {
                            loadPostSocialState(post.id, activeUserId)
                        }
                        likedByCurrentUser = loaded.likedByCurrentUser
                        likeCount = loaded.likeCount
                    }

                    LaunchedEffect(post.id) {
                        commentsForPost = withContext(Dispatchers.IO) { loadPostComments(post.id) }
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface),
                        shape = RoundedCornerShape(0.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = profileUser?.displayName ?: stringResource(R.string.profile_nightlife_user),
                                color = NightLifeStyle.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                        BackendPhoto(
                            source = postWithCover.coverPhotoUrl,
                            contentDescription = stringResource(R.string.profile_post_photo_content_description),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (activeUserId.isNullOrBlank()) return@IconButton
                                        postDetailScope.launch {
                                            val updated = withContext(Dispatchers.IO) {
                                                togglePostLike(post.id, activeUserId)
                                                loadPostSocialState(post.id, activeUserId)
                                            }
                                            likedByCurrentUser = updated.likedByCurrentUser
                                            likeCount = updated.likeCount
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FavoriteBorder,
                                        contentDescription = stringResource(R.string.profile_like_content_description),
                                        tint = if (likedByCurrentUser) Color(0xFFDC2626) else NightLifeStyle.TextPrimary
                                    )
                                }
                            }
                            if (canDeletePost) {
                                TextButton(
                                    onClick = {
                                        postDetailScope.launch {
                                            isDeletingPost = true
                                            viewModel.deletePost(
                                                profileUserId = profileUserId ?: post.userId,
                                                postId = post.id,
                                                viewerUserId = currentUserId
                                            ) { deleted ->
                                                if (deleted) onBack()
                                            }
                                            isDeletingPost = false
                                        }
                                    },
                                    enabled = !isDeletingPost
                                ) {
                                    Text(
                                        text = if (isDeletingPost) {
                                            stringResource(R.string.action_deleting)
                                        } else {
                                            stringResource(R.string.action_delete_post)
                                        },
                                        color = Color(0xFFDC2626)
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                            Text(
                                text = when {
                                    likeCount <= 0 -> stringResource(R.string.profile_be_first_like)
                                    likeCount == 1 && likedByCurrentUser -> stringResource(R.string.profile_liked_by_you)
                                    likeCount == 1 -> stringResource(R.string.profile_one_like)
                                    likedByCurrentUser -> stringResource(
                                        R.string.profile_liked_by_you_and_others_format,
                                        likeCount - 1
                                    )
                                    else -> stringResource(R.string.profile_likes_count_format, likeCount)
                                },
                                color = NightLifeStyle.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            post.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                                Text(
                                    text = "${profileUser?.displayName ?: stringResource(R.string.profile_user_fallback)} $caption",
                                    color = NightLifeStyle.TextPrimary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            Text(
                                text = if (commentsForPost.isEmpty()) {
                                    stringResource(R.string.profile_no_comments)
                                } else {
                                    stringResource(R.string.profile_comments_title)
                                },
                                color = NightLifeStyle.TextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            commentsForPost.takeLast(2).forEach { comment ->
                                Text(
                                    text = "${comment.authorName} ${comment.text}",
                                    color = NightLifeStyle.TextSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = inlineCommentInput[post.id] ?: "",
                                    onValueChange = { inlineCommentInput[post.id] = it },
                                    placeholder = { Text(stringResource(R.string.profile_add_comment_placeholder)) },
                                    modifier = Modifier.weight(1f),
                                    colors = profileOutlinedFieldColors()
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Button(
                                    onClick = {
                                        val newComment = (inlineCommentInput[post.id] ?: "").trim()
                                        if (newComment.isNotBlank()) {
                                            postDetailScope.launch {
                                                isSubmittingComment = true
                                                withContext(Dispatchers.IO) {
                                                    addPostComment(
                                                        profilePostId = post.id,
                                                        userId = activeUserId,
                                                        authorName = activeDisplayName,
                                                        text = newComment
                                                    )
                                                }
                                                commentsForPost = withContext(Dispatchers.IO) {
                                                    loadPostComments(post.id)
                                                }
                                                inlineCommentInput[post.id] = ""
                                                isSubmittingComment = false
                                            }
                                        }
                                    }
                                    ,
                                    enabled = !isSubmittingComment
                                ) {
                                    Text(
                                        if (isSubmittingComment) {
                                            stringResource(R.string.profile_posting)
                                        } else {
                                            stringResource(R.string.action_post)
                                        }
                                    )
                                }
                            }
                            Text(
                                text = formatEpochMillis(post.createdAt),
                                color = NightLifeStyle.TextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 6.dp, bottom = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileUsersListScaffold(
    title: String,
    users: List<com.yourapp.model.User>,
    currentPage: Int,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToChats: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToStore: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, color = NightLifeStyle.TextPrimary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                navigationIcon = {
                    Button(onClick = onBack) { Text(stringResource(R.string.action_back), color = Color.White) }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.action_settings), tint = NightLifeStyle.TextSecondary)
                    }
                }
            )
        },
        bottomBar = {
            ProfileBottomBar(
                currentPage = currentPage,
                onNavigateToHome = onNavigateToHome,
                onNavigateToChats = onNavigateToChats,
                onNavigateToMap = onNavigateToMap,
                onNavigateToStore = onNavigateToStore,
                onNavigateToProfile = onNavigateToProfile
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NightLifeStyle.ScreenBackground)
        ) {
            if (users.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.profile_no_users),
                        color = NightLifeStyle.TextSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(users, key = { it.id.toString() }) { user ->
                    val displayName = user.displayName ?: user.email.substringBefore("@")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenUserProfile(user.id.toString()) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(NightLifeStyle.MutedSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = displayName.firstOrNull()?.uppercase() ?: "?",
                                color = NightLifeStyle.TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = displayName,
                            color = NightLifeStyle.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileBottomBar(
    currentPage: Int,
    onNavigateToHome: () -> Unit,
    onNavigateToChats: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToStore: () -> Unit,
    onNavigateToProfile: () -> Unit
) {
    BottomAppBar(containerColor = NightLifeStyle.Surface) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateToHome) {
                Icon(
                    Icons.Filled.Home,
                    contentDescription = stringResource(R.string.nav_home),
                    tint = if (currentPage == 0) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                )
            }
            IconButton(onClick = onNavigateToChats) {
                Icon(
                    Icons.Filled.Email,
                    contentDescription = stringResource(R.string.nav_chats),
                    tint = if (currentPage == 1) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                )
            }
            IconButton(onClick = onNavigateToMap) {
                Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = stringResource(R.string.nav_map),
                    tint = if (currentPage == 2) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                )
            }
            IconButton(onClick = onNavigateToStore) {
                Icon(
                    Icons.Filled.ShoppingCart,
                    contentDescription = stringResource(R.string.nav_store),
                    tint = if (currentPage == 3) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                )
            }
            IconButton(onClick = onNavigateToProfile) {
                Icon(
                    Icons.Filled.Person,
                    contentDescription = stringResource(R.string.nav_profile),
                    tint = if (currentPage == 4) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                )
            }
        }
    }
}

private fun formatEpochMillis(epochMillis: Long): String {
    val formatter = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}

@Composable
private fun profileOutlinedFieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedContainerColor = NightLifeStyle.ElevatedSurface,
    unfocusedContainerColor = NightLifeStyle.ElevatedSurface,
    disabledContainerColor = NightLifeStyle.ElevatedSurface,
    focusedBorderColor = NightLifeStyle.Cyan,
    unfocusedBorderColor = NightLifeStyle.MutedSurface,
    focusedTextColor = NightLifeStyle.TextPrimary,
    unfocusedTextColor = NightLifeStyle.TextPrimary,
    focusedLabelColor = NightLifeStyle.Cyan,
    unfocusedLabelColor = NightLifeStyle.TextSecondary,
    focusedPlaceholderColor = NightLifeStyle.TextSecondary,
    unfocusedPlaceholderColor = NightLifeStyle.TextSecondary
)

internal fun resolveProfileViewerId(currentUserId: String?): String? {
    return currentUserId?.takeIf { it.isNotBlank() }
}

internal fun buildProfileVenueLookupUserIds(
    profileUserId: String?,
    currentUserId: String?,
    resolvedProfileLocalUserId: String?
): List<String> {
    val normalizedProfileUserId = profileUserId?.trim()
    val normalizedCurrentUserId = currentUserId?.trim()
    val normalizedResolvedLocalId = resolvedProfileLocalUserId?.trim()
    val isOwnProfile = !normalizedProfileUserId.isNullOrBlank()
        && normalizedProfileUserId == normalizedCurrentUserId

    val candidates = mutableListOf<String>()
    if (isOwnProfile && !normalizedCurrentUserId.isNullOrBlank()) {
        candidates += normalizedCurrentUserId
    }
    if (!normalizedResolvedLocalId.isNullOrBlank()) {
        candidates += normalizedResolvedLocalId
    }
    if (!normalizedProfileUserId.isNullOrBlank()) {
        candidates += normalizedProfileUserId
    }
    if (!isOwnProfile && !normalizedCurrentUserId.isNullOrBlank()) {
        // Keep own id as a final fallback for edge-case transitions.
        candidates += normalizedCurrentUserId
    }
    return candidates.distinct()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPostSheet(
    venues: List<Venue>,
    onDismiss: () -> Unit,
    onSubmit: (caption: String, selectedImageUris: List<Uri>, taggedVenue: Venue?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var caption by remember { mutableStateOf("") }
    var selectedImageUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var venueMenuExpanded by remember { mutableStateOf(false) }
    var selectedVenue by remember { mutableStateOf<Venue?>(null) }
    var venueSearchQuery by remember { mutableStateOf("") }
    val filteredVenues = remember(venues, venueSearchQuery) {
        val normalizedVenueSearchQuery = venueSearchQuery.trim().lowercase()
        venues
            .sortedBy { it.name }
            .filter { venue ->
                normalizedVenueSearchQuery.isEmpty() ||
                    venue.name.lowercase().contains(normalizedVenueSearchQuery) ||
                    (venue.address?.lowercase()?.contains(normalizedVenueSearchQuery) == true) ||
                    venue.type.lowercase().contains(normalizedVenueSearchQuery) ||
                    (venue.types?.lowercase()?.contains(normalizedVenueSearchQuery) == true)
            }
    }
    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        selectedImageUris = uris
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
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = stringResource(R.string.profile_create_post_title),
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = NightLifeStyle.TextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    pickImageLauncher.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (selectedImageUris.isEmpty()) {
                        stringResource(R.string.profile_select_photos)
                    } else {
                        stringResource(R.string.profile_change_photos)
                    }
                )
            }
            if (selectedImageUris.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                BackendPhoto(
                    source = selectedImageUris.first().toString(),
                    contentDescription = stringResource(R.string.profile_selected_post_photo_content_description),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Text(
                    text = stringResource(R.string.profile_selected_photos_count_format, selectedImageUris.size),
                    color = NightLifeStyle.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.profile_caption_label)) },
                placeholder = { Text(stringResource(R.string.profile_caption_placeholder)) },
                colors = profileOutlinedFieldColors()
            )
            Spacer(modifier = Modifier.height(10.dp))
            ExposedDropdownMenuBox(
                expanded = venueMenuExpanded,
                onExpandedChange = { venueMenuExpanded = !venueMenuExpanded }
            ) {
                OutlinedTextField(
                    value = venueSearchQuery,
                    onValueChange = {
                        venueSearchQuery = it
                        if (!venueMenuExpanded) venueMenuExpanded = true
                        if (selectedVenue != null && it != selectedVenue?.name) {
                            selectedVenue = null
                        }
                    },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth(),
                    label = { Text(stringResource(R.string.profile_tagged_venue_label)) },
                    placeholder = { Text(stringResource(R.string.profile_search_venue_placeholder)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = venueMenuExpanded) },
                    colors = profileOutlinedFieldColors()
                )
                DropdownMenu(
                    expanded = venueMenuExpanded,
                    onDismissRequest = { venueMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.profile_no_venue_tag)) },
                        onClick = {
                            selectedVenue = null
                            venueSearchQuery = ""
                            venueMenuExpanded = false
                        }
                    )
                    filteredVenues.forEach { venue ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (venue.address.isNullOrBlank()) venue.name
                                    else "${venue.name} • ${venue.address}"
                                )
                            },
                            onClick = {
                                selectedVenue = venue
                                venueSearchQuery = venue.name
                                venueMenuExpanded = false
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    Log.d(
                        "NightLifeProfileScreen",
                        "Post button tapped (photoCount=${selectedImageUris.size}, captionLength=${caption.trim().length})"
                    )
                    onSubmit(caption.trim(), selectedImageUris, selectedVenue)
                },
                enabled = selectedImageUris.isNotEmpty() || caption.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_post))
            }
        }
    }
}

@Composable
private fun BackendPhoto(
    source: String?,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    if (!source.isNullOrBlank()) {
        AsyncImage(
            model = source,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier.background(Color(0xFFE2E8F0)),
            contentAlignment = Alignment.Center
        ) {
            Text(stringResource(R.string.profile_no_post_photo), color = Color(0xFF64748B), fontSize = 12.sp)
        }
    }
}

private suspend fun uploadPhotoToFirebaseStorage(
    context: Context,
    sourceUri: Uri,
    userId: String
): String? {
    return withContext(Dispatchers.IO) {
        tryUploadPhotoToFirebaseStorage(context, sourceUri, userId)
    }
}

private fun tryUploadPhotoToFirebaseStorage(
    context: Context,
    sourceUri: Uri,
    userId: String
): String? {
    return try {
        val firebaseApp = FirebaseApp.initializeApp(context) ?: return null
        val storage = FirebaseStorage.getInstance(firebaseApp)
        val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() } ?: return null
        val storageUserId = FirebaseAuth.getInstance().currentUser?.uid ?: userId
        val remotePath = "${ProfilePostDefaults.STORAGE_FOLDER}/$storageUserId/" +
            "${ProfilePostDefaults.STORAGE_FILE_PREFIX}${System.currentTimeMillis()}${ProfilePostDefaults.STORAGE_IMAGE_EXTENSION}"
        val fileRef = storage.reference.child(remotePath)
        Tasks.await(fileRef.putBytes(bytes))
        Tasks.await(fileRef.downloadUrl).toString()
    } catch (error: Exception) {
        Log.e("NightLifeProfileScreen", "Failed to upload selected post photo", error)
        null
    }
}

private data class PostCommentUi(
    val authorName: String,
    val text: String
)

private data class PostSocialState(
    val likedByCurrentUser: Boolean,
    val likeCount: Int
)

private fun socialDocId(profilePostId: Long, userId: String): String {
    return "${profilePostId}_$userId"
}

private fun loadPostSocialState(profilePostId: Long, currentUserId: String?): PostSocialState {
    val firestore = FirebaseFirestore.getInstance()
    val likeDocs = runCatching {
        Tasks.await(
            firestore.collection(FirestoreCollections.POST_LIKES)
                .whereEqualTo(FirestoreFields.PROFILE_POST_ID, profilePostId)
                .get()
        ).documents
    }.getOrDefault(emptyList())
    val likedByCurrentUser = if (currentUserId.isNullOrBlank()) {
        false
    } else {
        likeDocs.any { it.getString(FirestoreFields.USER_ID) == currentUserId }
    }
    return PostSocialState(
        likedByCurrentUser = likedByCurrentUser,
        likeCount = likeDocs.size
    )
}

private fun togglePostLike(profilePostId: Long, currentUserId: String) {
    val firestore = FirebaseFirestore.getInstance()
    val likeDocumentId = socialDocId(profilePostId, currentUserId)
    val likeDocumentReference = firestore.collection(FirestoreCollections.POST_LIKES).document(likeDocumentId)
    val existingLikeSnapshot = runCatching { Tasks.await(likeDocumentReference.get()) }.getOrNull()
    if (existingLikeSnapshot?.exists() == true) {
        runCatching { Tasks.await(likeDocumentReference.delete()) }
    } else {
        runCatching {
            Tasks.await(
                likeDocumentReference.set(
                    mapOf(
                        FirestoreFields.PROFILE_POST_ID to profilePostId,
                        FirestoreFields.USER_ID to currentUserId,
                        FirestoreFields.CREATED_AT to System.currentTimeMillis()
                    )
                )
            )
        }
    }
}

private fun loadPostComments(profilePostId: Long): List<PostCommentUi> {
    val firestore = FirebaseFirestore.getInstance()
    val commentDocuments = runCatching {
        Tasks.await(
            firestore.collection(FirestoreCollections.POST_COMMENTS)
                .whereEqualTo(FirestoreFields.PROFILE_POST_ID, profilePostId)
                .get()
        ).documents
    }.getOrDefault(emptyList())
    return commentDocuments
        .sortedBy { it.getLong(FirestoreFields.CREATED_AT) ?: 0L }
        .mapNotNull { commentDocument ->
            val text = commentDocument.getString(FirestoreFields.TEXT)?.trim().orEmpty()
            if (text.isBlank()) return@mapNotNull null
            PostCommentUi(
                authorName = commentDocument.getString(FirestoreFields.AUTHOR_NAME).orEmpty()
                    .ifBlank { ProfilePostDefaults.COMMENT_AUTHOR_NAME },
                text = text
            )
        }
}

private fun addPostComment(
    profilePostId: Long,
    userId: String?,
    authorName: String,
    text: String
) {
    if (userId.isNullOrBlank() || text.isBlank()) return
    val firestore = FirebaseFirestore.getInstance()
    runCatching {
        Tasks.await(
            firestore.collection(FirestoreCollections.POST_COMMENTS)
                .document()
                .set(
                    mapOf(
                        FirestoreFields.PROFILE_POST_ID to profilePostId,
                        FirestoreFields.USER_ID to userId,
                        FirestoreFields.AUTHOR_NAME to authorName,
                        FirestoreFields.TEXT to text,
                        FirestoreFields.CREATED_AT to System.currentTimeMillis()
                    )
                )
        )
    }
}
