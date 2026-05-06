package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "backend and MVVM for the chats is built out" → Chat flow: selectedChatThreadId state, ChatsScreen vs ChatDetailScreen,
//         currentUserId from AppData, onOpenChat/onStartNewChat; clearAndInsertSampleData clears chat threads then inserts one thread + participants + sample messages.
// Prompt: "fix the navigation for on the home screen where it says where your friends are going it should navigate to another screen that is a friends feed screen. Do not implement yet just fix navigation"
//         → showFriendsFeed state; when on home, Social card navigates to FriendsFeedScreen; onBack returns to home.
// Prompt (Agent 6, PROFILE_PAGE_BACKEND_PLAN.md):
//   1) Profile tab (page 4) should show the new profile screen using ProfileViewModel, pass profileUserId and onNavigate callbacks,
//      and support sub-screens (followers/following/post detail) with back clearing sub-screen state.
//   2) In sample data seeding, insert at least one ProfilePost and one or two Photos linked by profilePostId.
//   3) Add a short MainActivity comment describing profile navigation + sample profile posts for this backend plan.
// Prompt: "Implement Firebase-Primary Data Migration Plan"
//         → AppData bootstrap now pulls Firebase-first through repositories and hydrates Room cache.

// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Moved auth validation/error messages and repeated defaults into shared constants/resources and reduced duplicate auth flow checks.

import android.os.Bundle
import android.net.Uri
import android.util.Patterns
import androidx.activity.result.ActivityResult
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.yourapp.database.NightlifeApplication
import kotlinx.coroutines.withContext
import com.yourapp.model.Bar
import com.yourapp.model.Friend
import com.yourapp.model.User
import com.yourapp.model.Going
import com.yourapp.model.Activity
import com.yourapp.ui.theme.AndroidNightlifeAppTheme
import com.yourapp.ui.theme.NightLifeStyle
import com.yourapp.viewmodel.MapViewModel
import com.yourapp.viewmodel.MapViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    // Profile backend plan: profile tab can route to followers/following/post detail sub-screens.
    private sealed interface ProfileSubScreen {
        data object None : ProfileSubScreen
        data object Followers : ProfileSubScreen
        data object Following : ProfileSubScreen
        data class PostDetail(val postId: Long) : ProfileSubScreen
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            AndroidNightlifeAppTheme(dynamicColor = false) {
                var signedInUserId by remember { mutableStateOf<String?>(null) }
                var hasCheckedSavedSession by remember { mutableStateOf(false) }
                var currentPage by remember { mutableStateOf(0) }
                var selectedChatThreadId by remember { mutableStateOf<Long?>(null) }
                var showFriendsFeed by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }
                var isSavingSettings by remember { mutableStateOf(false) }
                var settingsRefreshKey by remember { mutableStateOf(0) }
                var selectedProfileSubScreen by remember { mutableStateOf<ProfileSubScreen>(ProfileSubScreen.None) }
                var selectedBarVenueId by remember { mutableStateOf<String?>(null) }
                val firebaseAuth = remember { FirebaseAuth.getInstance() }
                val scope = androidx.compose.runtime.rememberCoroutineScope()

                LaunchedEffect(firebaseAuth) {
                    // Restore persisted Firebase session so users don't need to sign in again each launch.
                    signedInUserId = restoreSessionUserId(firebaseAuth.currentUser)
                    hasCheckedSavedSession = true
                }

                DisposableEffect(firebaseAuth) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        val user = auth.currentUser
                        if (user == null) {
                            signedInUserId = null
                            hasCheckedSavedSession = true
                            currentPage = 0
                            selectedChatThreadId = null
                            showFriendsFeed = false
                            showSettings = false
                            selectedProfileSubScreen = ProfileSubScreen.None
                            selectedBarVenueId = null
                        } else {
                            scope.launch {
                                val restoredUserId = restoreSessionUserId(user)
                                if (restoredUserId != null) {
                                    signedInUserId = restoredUserId
                                    hasCheckedSavedSession = true
                                } else {
                                    auth.signOut()
                                    hasCheckedSavedSession = true
                                }
                            }
                        }
                    }
                    firebaseAuth.addAuthStateListener(listener)
                    onDispose { firebaseAuth.removeAuthStateListener(listener) }
                }

                if (!hasCheckedSavedSession) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(NightLifeStyle.ScreenBackground)
                    )
                } else if (signedInUserId == null) {
                    NightLifeAuthScreen(
                        onSignedIn = { userId ->
                            signedInUserId = userId
                            currentPage = 0
                            selectedChatThreadId = null
                            showFriendsFeed = false
                            showSettings = false
                            selectedProfileSubScreen = ProfileSubScreen.None
                            selectedBarVenueId = null
                        }
                    )
                } else AppDataProvider(activeUserId = signedInUserId, refreshKey = settingsRefreshKey) {
                    val appData = LocalAppData.current
                    val nightlifeApplication = application as? NightlifeApplication
                    val mapViewModel: MapViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                        factory = MapViewModelFactory(application)
                    )
                    val mapVenues by mapViewModel.venues.collectAsState()
                    val friendCheckinsByVenueId = appData.friendCheckinsByVenueId
                    val checkedInFriendNames = friendCheckinsByVenueId.values.flatten().toSet()
                    val totalGoingByVenueId = appData.totalGoingByVenueId
                    val selectedBarVenue = (if (mapVenues.isNotEmpty()) mapVenues else appData.venues)
                        .firstOrNull { it.id == selectedBarVenueId }
                    val resolvedSelectedBarVenue by androidx.compose.runtime.produceState<com.yourapp.model.Venue?>(
                        initialValue = selectedBarVenue,
                        selectedBarVenueId,
                        appData.venues,
                        mapVenues,
                        settingsRefreshKey
                    ) {
                        value = withContext(Dispatchers.IO) {
                            val venueId = selectedBarVenueId ?: return@withContext null
                            selectedBarVenue
                                ?: appData.venues.firstOrNull { it.id == venueId }
                                ?: mapVenues.firstOrNull { it.id == venueId }
                                ?: nightlifeApplication?.venueRepository?.getById(venueId)
                                ?: nightlifeApplication?.venueCacheRepository?.getVenueById(venueId)
                                ?: nightlifeApplication?.activityRepository?.getLatestVenueNameByVenueId(venueId)?.let { venueName ->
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
                                ?: nightlifeApplication?.goingRepository?.getCurrentNightAll()
                                    ?.firstOrNull { it.venueId == venueId }
                                    ?.let { going ->
                                        com.yourapp.model.Venue(
                                            id = going.venueId,
                                            name = going.venueName?.takeIf { it.isNotBlank() } ?: VenueDefaults.UNKNOWN_BAR_NAME,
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
                    val venueSourceForHome = if (mapVenues.isNotEmpty()) mapVenues else appData.venues
                    val taggedPostCoverByVenueId by androidx.compose.runtime.produceState<Map<String, String?>>(
                        initialValue = emptyMap(),
                        venueSourceForHome,
                        settingsRefreshKey
                    ) {
                        value = withContext(Dispatchers.IO) {
                            val profilePostRepository = nightlifeApplication?.profilePostRepository
                                ?: return@withContext emptyMap()
                            val taggedPostsWithCover = profilePostRepository.getAllPostsWithCover()
                            taggedPostCoverByVenueId(
                                posts = taggedPostsWithCover,
                                venues = venueSourceForHome
                            )
                        }
                    }
                    val barsFromDb = venueSourceForHome
                        .sortedByDescending { totalGoingByVenueId[it.id] ?: 0 }
                        .mapIndexed { venueIndex, venue ->
                        val checkinSummary = formatFriendCheckinSummary(
                            friendCheckinsByVenueId[venue.id].orEmpty()
                        )
                        Bar(
                            id = venueIndex,
                            venueId = venue.id,
                            name = venue.name,
                            imageRes = R.drawable.map_placeholder,
                            taggedPostImageUrl = taggedPostCoverByVenueId[venue.id],
                            rating = venue.rating ?: 0.0,
                            distance = venue.address ?: "",
                            tags = listOf(venue.type),
                            status = "",
                            friendCheckinSummary = checkinSummary
                        )
                    }
                    val friendsFromDb = appData.friends.mapIndexed { friendIndex, friendUser ->
                        Friend(
                            id = friendIndex,
                            name = friendUser.displayName ?: friendUser.email.substringBefore("@"),
                            avatarRes = R.drawable.ic_avatar_placeholder
                        )
                    }
                    val bars = barsFromDb
                    val friends = friendsFromDb
                    val currentUserId = appData.currentUser?.id?.toString()
                    var selectedProfileUserId by remember(currentUserId) { mutableStateOf(currentUserId) }
                    val scope = androidx.compose.runtime.rememberCoroutineScope()

                    if (showSettings) {
                        NightLifeSettingsScreen(
                            currentUser = appData.currentUser,
                            isSaving = isSavingSettings,
                            onBack = { showSettings = false },
                            onSaveProfile = { displayName, bio, isPrivate, newProfilePhotoBytes ->
                                val userId = currentUserId ?: return@NightLifeSettingsScreen
                                scope.launch {
                                    isSavingSettings = true
                                    val updated = withContext(Dispatchers.IO) {
                                        updateUserSettings(
                                            localUserId = userId,
                                            displayName = displayName,
                                            bio = bio,
                                            isPrivate = isPrivate,
                                            newProfilePhotoBytes = newProfilePhotoBytes
                                        )
                                    }
                                    isSavingSettings = false
                                    if (updated) settingsRefreshKey += 1
                                }
                            },
                            onLogout = {
                                buildGoogleSignInClient(this@MainActivity).signOut()
                                FirebaseAuth.getInstance().signOut()
                                signedInUserId = null
                                currentPage = 0
                                selectedChatThreadId = null
                                showFriendsFeed = false
                                showSettings = false
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedBarVenueId = null
                            }
                        )
                    } else {
                        when (currentPage) {
                    0 -> {
                        if (showFriendsFeed) {
                            NightLifeFriendsFeedScreen(
                                currentUserId = signedInUserId,
                                onOpenSettings = { showSettings = true },
                                onOpenUserProfile = { userId ->
                                    showFriendsFeed = false
                                    currentPage = 4
                                    selectedProfileSubScreen = ProfileSubScreen.None
                                    selectedProfileUserId = userId
                                },
                                onOpenBarDetails = { venueId ->
                                    selectedBarVenueId = venueId
                                },
                                onBack = { showFriendsFeed = false }
                            )
                        } else {
                            NightLifeHomeScreen(
                                mockBars = bars,
                                mockFriends = friends,
                                checkedInFriendNames = checkedInFriendNames,
                                mapImageRes = R.drawable.map_placeholder,
                                currentPage = currentPage,
                                onNavigateToHome = { },
                                onNavigateToChats = { currentPage = 1; showFriendsFeed = false; selectedProfileSubScreen = ProfileSubScreen.None },
                                onNavigateToFriendsFeed = { showFriendsFeed = true },
                                onNavigateToMap = { currentPage = 2; showFriendsFeed = false; selectedProfileSubScreen = ProfileSubScreen.None },
                                onNavigateToStore = { currentPage = 3; showFriendsFeed = false; selectedProfileSubScreen = ProfileSubScreen.None },
                                onOpenSettings = { showSettings = true },
                                onMiniMapViewportChanged = mapViewModel::onViewportIdle,
                                onOpenBarDetails = { venueId ->
                                    selectedBarVenueId = venueId
                                },
                                onNavigateToProfile = {
                                    currentPage = 4
                                    showFriendsFeed = false
                                    selectedProfileSubScreen = ProfileSubScreen.None
                                    selectedProfileUserId = currentUserId
                                }
                            )
                        }
                    }
                    1 -> {
                        if (selectedChatThreadId == null) {
                            NightLifeChatScreen(
                                currentUserId = currentUserId,
                                mockFriends = friends,
                                friendsForNewChat = appData.friends,
                                currentPage = currentPage,
                                onOpenChat = { selectedChatThreadId = it },
                                onOpenUserProfile = { userId ->
                                    currentPage = 4
                                    selectedChatThreadId = null
                                    selectedProfileSubScreen = ProfileSubScreen.None
                                    selectedProfileUserId = userId
                                },
                                onStartNewChat = { },
                                onNavigateToHome = { currentPage = 0; selectedChatThreadId = null },
                                onNavigateToChats = { },
                                onNavigateToMap = { currentPage = 2; selectedChatThreadId = null },
                                onNavigateToStore = { currentPage = 3; selectedChatThreadId = null },
                                onOpenSettings = { showSettings = true },
                                onNavigateToProfile = {
                                    currentPage = 4
                                    selectedChatThreadId = null
                                    selectedProfileSubScreen = ProfileSubScreen.None
                                    selectedProfileUserId = currentUserId
                                }
                            )
                        } else {
                            NightLifeChatDetailScreen(
                                threadId = selectedChatThreadId!!,
                                currentUserId = currentUserId ?: "",
                                onOpenSettings = { showSettings = true },
                                onBack = { selectedChatThreadId = null }
                            )
                        }
                    }
                    2 -> NightLifeMapScreen(
                        venues = mapVenues,
                        onViewportChanged = { viewport -> mapViewModel.onViewportIdle(viewport) },
                        resolveMapSearch = { query -> mapViewModel.resolveSearchToLatLng(query) },
                        currentPage = currentPage,
                        onNavigateToHome = { currentPage = 0 },
                        onNavigateToChats = { currentPage = 1 },
                        onNavigateToMap = { },
                        onNavigateToStore = { currentPage = 3},
                        onOpenSettings = { showSettings = true },
                        onOpenBarDetails = { venueId -> selectedBarVenueId = venueId },
                        onNavigateToProfile = {
                            currentPage = 4
                            selectedProfileSubScreen = ProfileSubScreen.None
                            selectedProfileUserId = currentUserId
                        }
                    )
                    3 -> NightLifeStoreScreen(
                        currentUserId = currentUserId,
                        ticketListings = appData.ticketListings,
                        myTickets = appData.myTickets,
                        mockFriends = friends,
                        currentPage = currentPage,
                        onNavigateToHome = { currentPage = 0 },
                        onNavigateToChats = { currentPage = 1 },
                        onNavigateToMap = { currentPage = 2 },
                        onNavigateToStore = { },
                        onOpenSettings = { showSettings = true },
                        onNavigateToProfile = {
                            currentPage = 4
                            selectedProfileSubScreen = ProfileSubScreen.None
                            selectedProfileUserId = currentUserId
                        }
                    )
                    4 -> {
                        when (val subScreen = selectedProfileSubScreen) {
                        ProfileSubScreen.None -> NightLifeProfileScreen(
                            mockFriends = friends,
                            profileUserId = selectedProfileUserId,
                            currentUserId = currentUserId,
                            profileRefreshKey = settingsRefreshKey,
                            currentPage = currentPage,
                            onOpenFollowers = { selectedProfileSubScreen = ProfileSubScreen.Followers },
                            onOpenFollowing = { selectedProfileSubScreen = ProfileSubScreen.Following },
                            onOpenPostDetail = { postId -> selectedProfileSubScreen = ProfileSubScreen.PostDetail(postId) },
                            onNavigateToHome = {
                                currentPage = 0
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToChats = {
                                currentPage = 1
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToMap = {
                                currentPage = 2
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onOpenSettings = { showSettings = true },
                            onNavigateToStore = {
                                currentPage = 3
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onOpenBarDetails = { venueId -> selectedBarVenueId = venueId },
                            onNavigateToProfile = { selectedProfileSubScreen = ProfileSubScreen.None }
                        )
                        ProfileSubScreen.Followers -> NightLifeProfileFollowersScreen(
                            profileUserId = selectedProfileUserId,
                            currentPage = currentPage,
                            onBack = { selectedProfileSubScreen = ProfileSubScreen.None },
                            onOpenUserProfile = { userId ->
                                selectedProfileUserId = userId
                                selectedProfileSubScreen = ProfileSubScreen.None
                            },
                            onNavigateToHome = {
                                currentPage = 0
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToChats = {
                                currentPage = 1
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToMap = {
                                currentPage = 2
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onOpenSettings = { showSettings = true },
                            onNavigateToStore = {
                                currentPage = 3
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToProfile = { selectedProfileSubScreen = ProfileSubScreen.None }
                        )
                        ProfileSubScreen.Following -> NightLifeProfileFollowingScreen(
                            profileUserId = selectedProfileUserId,
                            currentPage = currentPage,
                            onBack = { selectedProfileSubScreen = ProfileSubScreen.None },
                            onOpenUserProfile = { userId ->
                                selectedProfileUserId = userId
                                selectedProfileSubScreen = ProfileSubScreen.None
                            },
                            onNavigateToHome = {
                                currentPage = 0
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToChats = {
                                currentPage = 1
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToMap = {
                                currentPage = 2
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onOpenSettings = { showSettings = true },
                            onNavigateToStore = {
                                currentPage = 3
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToProfile = { selectedProfileSubScreen = ProfileSubScreen.None }
                        )
                        is ProfileSubScreen.PostDetail -> NightLifeProfilePostDetailScreen(
                            profileUserId = selectedProfileUserId,
                            currentUserId = currentUserId,
                            postId = subScreen.postId,
                            currentPage = currentPage,
                            onBack = { selectedProfileSubScreen = ProfileSubScreen.None },
                            onNavigateToHome = {
                                currentPage = 0
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToChats = {
                                currentPage = 1
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToMap = {
                                currentPage = 2
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onOpenSettings = { showSettings = true },
                            onNavigateToStore = {
                                currentPage = 3
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
                            onNavigateToProfile = { selectedProfileSubScreen = ProfileSubScreen.None }
                        )
                        }
                    }
                    }

                    if (resolvedSelectedBarVenue != null) {
                        BarDetailsBottomSheet(
                            venue = resolvedSelectedBarVenue!!,
                            onDismiss = { selectedBarVenueId = null },
                            onOpenTickets = {
                                selectedBarVenueId = null
                                currentPage = 3
                                showFriendsFeed = false
                                selectedProfileSubScreen = ProfileSubScreen.None
                            },
                            onCheckIn = { venue ->
                                val userId = currentUserId ?: return@BarDetailsBottomSheet
                                val nightlifeApplication = application as? NightlifeApplication ?: return@BarDetailsBottomSheet
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        val now = System.currentTimeMillis()
                                        runCatching {
                                            nightlifeApplication.venueRepository.add(venue)
                                            nightlifeApplication.goingRepository.checkIn(
                                                userId = userId,
                                                venueId = venue.id,
                                                venueName = venue.name,
                                                createdAt = now
                                            )
                                            nightlifeApplication.activityRepository.add(
                                                Activity(
                                                    authorId = userId,
                                                    text = "${ActivityDefaults.CHECK_IN_TEXT_PREFIX} ${venue.name}",
                                                    venueName = venue.name,
                                                    venueId = venue.id,
                                                    timeAgo = ActivityDefaults.CHECK_IN_TIME_NOW,
                                                    createdAt = now
                                                )
                                            )
                                        }
                                    }
                                    settingsRefreshKey += 1
                                }
                            },
                            onCheckOut = { venue ->
                                val userId = currentUserId ?: return@BarDetailsBottomSheet
                                val nightlifeApplication = application as? NightlifeApplication ?: return@BarDetailsBottomSheet
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            nightlifeApplication.goingRepository.checkOut(userId = userId, venueId = venue.id)
                                        }
                                    }
                                    settingsRefreshKey += 1
                                }
                            },
                            refreshKey = settingsRefreshKey
                        )
                    }
                }
                }
            }
        }
    }

    /**
     * Loads user, venues, and friends from the database and provides them via LocalAppData
     * so any child composable can read with: LocalAppData.current
     */
    @Composable
    private fun AppDataProvider(
        activeUserId: String?,
        refreshKey: Int = 0,
        content: @Composable () -> Unit
    ) {
        var appData by remember { mutableStateOf(AppData.empty) }
        val context = LocalContext.current
        LaunchedEffect(activeUserId, refreshKey) {
            withContext(Dispatchers.IO) {
                try {
                    val nightlifeApplication = context.applicationContext as? NightlifeApplication
                    val firestore = FirebaseFirestore.getInstance()
                    val currentUser = if (!activeUserId.isNullOrBlank()) {
                        val remoteCurrentDoc = runCatching {
                            Tasks.await(
                                firestore.collection(FirestoreCollections.USERS)
                                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, activeUserId)
                                    .limit(1)
                                    .get()
                            ).documents.firstOrNull()
                        }.getOrNull()
                        val directCurrentDoc = if (remoteCurrentDoc != null) {
                            remoteCurrentDoc
                        } else {
                            runCatching { Tasks.await(firestore.collection(FirestoreCollections.USERS).document(activeUserId).get()) }
                                .getOrNull()
                                ?.takeIf { it.exists() }
                        }
                        directCurrentDoc?.let { doc -> mapFirestoreUserToLocalUser(doc, activeUserId) }
                    } else {
                        null
                    }
                    // Firebase is source of truth for auth/social; Room powers local venue/store cache.
                    val venues = runCatching {
                        nightlifeApplication?.venueRepository?.getAll() ?: emptyList()
                    }.getOrElse { emptyList() }
                    val ticketListings = runCatching {
                        nightlifeApplication?.ticketListingRepository?.getAll() ?: emptyList()
                    }.getOrElse { emptyList() }
                    val friends = if (currentUser != null) {
                        val currentUserIds = mutableSetOf(currentUser.id)
                        runCatching {
                            Tasks.await(
                                firestore.collection(FirestoreCollections.USERS)
                                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, currentUser.id)
                                    .limit(1)
                                    .get()
                            ).documents.firstOrNull()
                        }.getOrNull()?.let { currentUserIds += it.id }

                        val outgoingFriendshipDocs = currentUserIds.flatMap { userId ->
                            runCatching {
                                Tasks.await(
                                    firestore.collection(FirestoreCollections.FRIENDSHIPS)
                                        .whereEqualTo(FirestoreFields.USER_ID, userId)
                                        .get()
                                ).documents
                            }.getOrDefault(emptyList())
                        }
                        val incomingFriendshipDocs = currentUserIds.flatMap { userId ->
                            runCatching {
                                Tasks.await(
                                    firestore.collection(FirestoreCollections.FRIENDSHIPS)
                                        .whereEqualTo(FirestoreFields.FRIEND_ID, userId)
                                        .get()
                                ).documents
                            }.getOrDefault(emptyList())
                        }

                        val acceptedRequestTargets = currentUserIds.flatMap { userId ->
                            runCatching {
                                Tasks.await(
                                    firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                        .whereEqualTo(FirestoreFields.FROM_USER_ID, userId)
                                        .whereEqualTo(FirestoreFields.ACCEPTED, true)
                                        .get()
                                ).documents.mapNotNull { it.getString(FirestoreFields.TO_USER_ID) }
                            }.getOrDefault(emptyList())
                        }
                        val acceptedRequestSources = currentUserIds.flatMap { userId ->
                            runCatching {
                                Tasks.await(
                                    firestore.collection(FirestoreCollections.FRIEND_REQUESTS)
                                        .whereEqualTo(FirestoreFields.TO_USER_ID, userId)
                                        .whereEqualTo(FirestoreFields.ACCEPTED, true)
                                        .get()
                                ).documents.mapNotNull { it.getString(FirestoreFields.FROM_USER_ID) }
                            }.getOrDefault(emptyList())
                        }

                        val friendIds = mergeFriendIdentityIds(
                            outgoingFriendIds = outgoingFriendshipDocs.mapNotNull { it.getString(FirestoreFields.FRIEND_ID) },
                            incomingFriendIds = incomingFriendshipDocs.mapNotNull { it.getString(FirestoreFields.USER_ID) },
                            acceptedRequestTargets = acceptedRequestTargets,
                            acceptedRequestSources = acceptedRequestSources
                        )
                        friendIds.mapNotNull { friendId ->
                            val remoteFriendByLocalId = runCatching {
                                Tasks.await(
                                    firestore.collection(FirestoreCollections.USERS)
                                        .whereEqualTo(FirestoreFields.LOCAL_USER_ID, friendId)
                                        .limit(1)
                                        .get()
                                ).documents.firstOrNull()
                            }.getOrNull()
                            val remoteFriendDoc = remoteFriendByLocalId ?: runCatching {
                                Tasks.await(firestore.collection(FirestoreCollections.USERS).document(friendId).get())
                            }.getOrNull()?.takeIf { it.exists() }
                            remoteFriendDoc?.let { mapFirestoreUserToLocalUser(it, friendId) }
                        }
                    } else emptyList()
                    val myTickets = if (currentUser != null) {
                        runCatching {
                            nightlifeApplication?.ticketRepository?.getByUserId(currentUser.id) ?: emptyList()
                        }.getOrElse { emptyList() }
                    } else emptyList()
                    val currentUserTonightVenueId = if (currentUser != null) {
                        runCatching {
                            nightlifeApplication?.goingRepository?.getCurrentNightByUserId(currentUser.id)?.venueId
                        }.getOrNull()
                    } else null
                    val tonightGoings = runCatching {
                        nightlifeApplication?.goingRepository?.getCurrentNightAll().orEmpty()
                    }.getOrElse { emptyList() }
                    val friendCheckinsByVenueId = if (currentUser != null) {
                        val friendNameById = friends.associate { friend ->
                            friend.id.toString() to (friend.displayName ?: friend.email.substringBefore("@"))
                        }
                        tonightGoings
                            .filter { friendNameById.containsKey(it.userId) }
                            .groupBy { it.venueId }
                            .mapValues { entry ->
                            entry.value.mapNotNull { going -> friendNameById[going.userId] }.distinct()
                        }
                    } else emptyMap()
                    val totalGoingByVenueId = tonightGoings
                        .groupBy { it.venueId }
                        .mapValues { (_, goings) -> goings.map { it.userId }.distinct().size }
                    appData = AppData(
                        currentUser = currentUser,
                        venues = venues,
                        friends = friends,
                        currentUserTonightVenueId = currentUserTonightVenueId,
                        friendCheckinsByVenueId = friendCheckinsByVenueId,
                        totalGoingByVenueId = totalGoingByVenueId,
                        ticketListings = ticketListings,
                        myTickets = myTickets
                    )
                } catch (_: Exception) { }
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalAppData provides appData, content = content)
    }

    private fun mapFirestoreUserToLocalUser(
        userDocumentSnapshot: com.google.firebase.firestore.DocumentSnapshot,
        fallbackLocalUserId: String
    ): User? {
        val localUserId = userDocumentSnapshot.getString(FirestoreFields.LOCAL_USER_ID) ?: fallbackLocalUserId
        val email = userDocumentSnapshot.getString(FirestoreFields.EMAIL) ?: return null
        val displayName = userDocumentSnapshot.getString(FirestoreFields.DISPLAY_NAME)
        val bio = userDocumentSnapshot.getString(FirestoreFields.BIO)
        val avatarUrl = userDocumentSnapshot.getString(FirestoreFields.AVATAR_URL)
        val isPrivate = userDocumentSnapshot.getBoolean(FirestoreFields.IS_PRIVATE) ?: true
        val userType = userDocumentSnapshot.getString(FirestoreFields.USER_TYPE) ?: AuthDefaults.STANDARD_USER_TYPE
        val createdAt = userDocumentSnapshot.getLong(FirestoreFields.CREATED_AT) ?: System.currentTimeMillis()
        val updatedAt = userDocumentSnapshot.getLong(FirestoreFields.UPDATED_AT)
        return User(
            id = localUserId,
            email = email,
            passwordHash = "firebase_auth",
            displayName = displayName,
            bio = bio,
            avatarUrl = avatarUrl,
            isPrivate = isPrivate,
            userType = userType,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    private fun formatFriendCheckinSummary(names: List<String>): String? {
        if (names.isEmpty()) return null
        val unique = names.distinct()
        return when (unique.size) {
            1 -> "${unique[0]} checked in"
            2 -> "${unique[0]}, ${unique[1]}"
            else -> "${unique[0]}, ${unique[1]}, and ${unique.size - 2} others"
        }
    }

    @Composable
    private fun NightLifeAuthScreen(
        onSignedIn: (String) -> Unit
    ) {
        val context = LocalContext.current
        val activity = context as ComponentActivity
        val firebaseAuth = FirebaseAuth.getInstance()
        val firestore = FirebaseFirestore.getInstance()
        val firebaseStorage = FirebaseStorage.getInstance()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val googleSignInClient = remember(activity) {
            buildGoogleSignInClient(activity)
        }
        var isRegisterMode by remember { mutableStateOf(false) }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var confirmPassword by remember { mutableStateOf("") }
        var isPasswordVisible by remember { mutableStateOf(false) }
        var isConfirmPasswordVisible by remember { mutableStateOf(false) }
        var hasPasswordFieldBeenFocused by remember { mutableStateOf(false) }
        var isPrivateAccount by remember { mutableStateOf(false) }
        var displayName by remember { mutableStateOf("") }
        var bio by remember { mutableStateOf("") }
        var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        val imagePickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            selectedPhotoUri = uri
        }
        val googleSignInLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            scope.launch {
                val authResult = withContext(Dispatchers.IO) {
                    signInWithGoogleResult(
                        result = result,
                        firebaseAuth = firebaseAuth,
                        firestore = firestore
                    )
                }
                when (authResult) {
                    is AuthResult.Error -> error = authResult.message
                    is AuthResult.Success -> {
                        error = null
                        selectedPhotoUri = null
                        onSignedIn(authResult.userId)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NightLifeStyle.ScreenBackground)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (isRegisterMode) {
                    stringResource(R.string.auth_create_account_title)
                } else {
                    stringResource(R.string.auth_sign_in_title)
                },
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = NightLifeStyle.TextPrimary
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.auth_email_label)) },
                modifier = Modifier.fillMaxWidth(),
                colors = nightlifeAuthTextFieldColors()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.auth_password_label)) },
                visualTransformation = if (isPasswordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation(mask = '*')
                },
                trailingIcon = {
                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                        Icon(
                            imageVector = if (isPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (isPasswordVisible) {
                                stringResource(R.string.auth_hide_password_content_description)
                            } else {
                                stringResource(R.string.auth_show_password_content_description)
                            },
                            tint = NightLifeStyle.TextSecondary
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) hasPasswordFieldBeenFocused = true
                    },
                colors = nightlifeAuthTextFieldColors()
            )
            if (isRegisterMode && (hasPasswordFieldBeenFocused || password.isNotBlank())) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = AuthMessages.WEAK_PASSWORD,
                    color = if (isValidRegistrationPassword(password)) NightLifeStyle.Success else NightLifeStyle.Warning,
                    fontSize = 12.sp
                )
            }
            if (isRegisterMode) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text(stringResource(R.string.auth_confirm_password_label)) },
                    visualTransformation = if (isConfirmPasswordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation(mask = '*')
                    },
                    trailingIcon = {
                        IconButton(onClick = { isConfirmPasswordVisible = !isConfirmPasswordVisible }) {
                            Icon(
                                imageVector = if (isConfirmPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (isConfirmPasswordVisible) {
                                    stringResource(R.string.auth_hide_password_content_description)
                                } else {
                                    stringResource(R.string.auth_show_password_content_description)
                                },
                                tint = NightLifeStyle.TextSecondary
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = nightlifeAuthTextFieldColors()
                )
                if (confirmPassword.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (confirmPassword == password) {
                            stringResource(R.string.auth_passwords_match)
                        } else {
                            AuthMessages.PASSWORDS_DO_NOT_MATCH
                        },
                        color = if (confirmPassword == password) NightLifeStyle.Success else NightLifeStyle.Warning,
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(stringResource(R.string.auth_display_name_optional_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = nightlifeAuthTextFieldColors()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(AuthDefaults.MAX_BIO_CHARACTERS) },
                    label = { Text(stringResource(R.string.auth_bio_optional_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = nightlifeAuthTextFieldColors(),
                    supportingText = {
                        Text(
                            text = "${bio.length}/${AuthDefaults.MAX_BIO_CHARACTERS}",
                            color = NightLifeStyle.TextSecondary
                        )
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isPrivateAccount) {
                        stringResource(R.string.auth_private_account_label)
                    } else {
                        stringResource(R.string.auth_public_account_label)
                    },
                    color = NightLifeStyle.TextSecondary,
                    fontSize = 13.sp
                )
                Switch(
                    checked = isPrivateAccount,
                    onCheckedChange = { isPrivateAccount = it },
                    colors = nightlifeAuthSwitchColors()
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
                        if (selectedPhotoUri == null) {
                            stringResource(R.string.auth_add_profile_photo)
                        } else {
                            stringResource(R.string.auth_change_profile_photo)
                        }
                    )
                }
                if (selectedPhotoUri != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(stringResource(R.string.auth_profile_photo_selected), color = NightLifeStyle.TextSecondary)
                }
            }
            error?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = it,
                    color = NightLifeStyle.Warning,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val normalizedEmail = email.trim().lowercase()
                    val typedPassword = password
                    if (normalizedEmail.isBlank() || typedPassword.isBlank()) {
                        error = AuthMessages.EMAIL_AND_PASSWORD_REQUIRED
                        return@Button
                    }
                    if (!isValidEmailAddress(normalizedEmail)) {
                        error = AuthMessages.INVALID_EMAIL_ADDRESS
                        return@Button
                    }
                    if (isRegisterMode && !isValidRegistrationPassword(typedPassword)) {
                        error = AuthMessages.WEAK_PASSWORD
                        return@Button
                    }
                    if (isRegisterMode && typedPassword != confirmPassword) {
                        error = AuthMessages.PASSWORDS_DO_NOT_MATCH
                        return@Button
                    }
                    scope.launch {
                        if (isRegisterMode) {
                            val registerResult = withContext(Dispatchers.IO) {
                                try {
                                    Tasks.await(
                                        firebaseAuth.createUserWithEmailAndPassword(
                                            normalizedEmail,
                                            typedPassword
                                        )
                                    )
                                    val firebaseUserId = firebaseAuth.currentUser?.uid
                                        ?: return@withContext AuthResult.Error(AuthMessages.ACCOUNT_CREATED_NO_FIREBASE_USER)
                                    val localUserId = uuidFromFirebaseUserId(firebaseUserId)
                                    val now = System.currentTimeMillis()
                                    val normalizedDisplayName = displayName.trim().takeIf { it.isNotBlank() }
                                    val normalizedBio = bio.trim().take(AuthDefaults.MAX_BIO_CHARACTERS).takeIf { it.isNotBlank() }
                                    val avatarUrl = selectedPhotoUri?.let { uri ->
                                        val avatarBytes = readUriBytes(context, uri) ?: return@let null
                                        uploadAuthAvatarToStorage(
                                            firebaseStorage = firebaseStorage,
                                            photoBytes = avatarBytes,
                                            firebaseUserId = firebaseUserId
                                        )
                                    }
                                    try {
                                        Tasks.await(
                                            firestore.collection(FirestoreCollections.USERS)
                                                .document(firebaseUserId)
                                                .set(
                                                    mapOf(
                                                        FirestoreFields.FIREBASE_UID to firebaseUserId,
                                                        FirestoreFields.LOCAL_USER_ID to localUserId.toString(),
                                                        FirestoreFields.EMAIL to normalizedEmail,
                                                        FirestoreFields.DISPLAY_NAME to normalizedDisplayName,
                                                        FirestoreFields.BIO to normalizedBio,
                                                        FirestoreFields.AVATAR_URL to avatarUrl,
                                                        FirestoreFields.IS_PRIVATE to isPrivateAccount,
                                                        FirestoreFields.USER_TYPE to AuthDefaults.STANDARD_USER_TYPE,
                                                        FirestoreFields.CREATED_AT to now,
                                                        FirestoreFields.UPDATED_AT to now
                                                    )
                                                )
                                        )
                                    } catch (_: Exception) {
                                        // Firestore profile doc is best effort; auth is the source of truth.
                                    }

                                    AuthResult.Success(localUserId.toString())
                                } catch (collisionError: FirebaseAuthUserCollisionException) {
                                    AuthResult.Error(AuthMessages.EMAIL_ALREADY_IN_USE)
                                } catch (weakPasswordError: FirebaseAuthWeakPasswordException) {
                                    AuthResult.Error(AuthMessages.WEAK_PASSWORD)
                                } catch (invalidCredentialsError: FirebaseAuthInvalidCredentialsException) {
                                    AuthResult.Error(
                                        if (invalidCredentialsError.errorCode == FirebaseAuthErrorCodes.INVALID_EMAIL) {
                                            AuthMessages.INVALID_EMAIL_ADDRESS
                                        } else {
                                            AuthMessages.CREATE_ACCOUNT_FAILED
                                        }
                                    )
                                } catch (networkError: FirebaseNetworkException) {
                                    AuthResult.Error(AuthMessages.NETWORK_ERROR)
                                } catch (authError: FirebaseAuthException) {
                                    AuthResult.Error(registrationAuthErrorMessage(authError))
                                } catch (registrationError: Exception) {
                                    AuthResult.Error(AuthMessages.CREATE_ACCOUNT_FAILED)
                                }
                            }
                            when (registerResult) {
                                is AuthResult.Error -> {
                                    error = registerResult.message
                                }
                                is AuthResult.Success -> {
                                    error = null
                                    selectedPhotoUri = null
                                    onSignedIn(registerResult.userId)
                                }
                            }
                        } else {
                            val loginResult = withContext(Dispatchers.IO) {
                                try {
                                    Tasks.await(
                                        firebaseAuth.signInWithEmailAndPassword(
                                            normalizedEmail,
                                            typedPassword
                                        )
                                    )
                                    val firebaseUserId = firebaseAuth.currentUser?.uid
                                        ?: return@withContext AuthResult.Error(AuthMessages.NO_FIREBASE_USER_FOUND)
                                    val localUserId = uuidFromFirebaseUserId(firebaseUserId)
                                    val now = System.currentTimeMillis()
                                    val userDoc = try {
                                        Tasks.await(
                                            firestore.collection(FirestoreCollections.USERS)
                                                .document(firebaseUserId)
                                                .get()
                                        )
                                    } catch (_: Exception) {
                                        null
                                    }
                                    val firestoreDisplayName = userDoc?.getString(FirestoreFields.DISPLAY_NAME)
                                    val firestoreBio = userDoc?.getString(FirestoreFields.BIO)
                                    val firestoreAvatarUrl = userDoc?.getString(FirestoreFields.AVATAR_URL)
                                    val firestoreIsPrivate = userDoc?.getBoolean(FirestoreFields.IS_PRIVATE) ?: true
                                    val firestoreUserType = userDoc?.getString(FirestoreFields.USER_TYPE) ?: AuthDefaults.STANDARD_USER_TYPE
                                    val firestoreEmail = userDoc?.getString(FirestoreFields.EMAIL) ?: normalizedEmail
                                    AuthResult.Success(localUserId.toString())
                                } catch (invalidUserError: FirebaseAuthInvalidUserException) {
                                    val message = when (invalidUserError.errorCode) {
                                        FirebaseAuthErrorCodes.USER_NOT_FOUND -> AuthMessages.NO_ACCOUNT_FOUND
                                        FirebaseAuthErrorCodes.USER_DISABLED -> AuthMessages.ACCOUNT_DISABLED
                                        else -> AuthMessages.SIGN_IN_ACCOUNT_FAILED
                                    }
                                    AuthResult.Error(message)
                                } catch (invalidCredentialsError: FirebaseAuthInvalidCredentialsException) {
                                    val emailExists = runCatching { isEmailRegistered(firestore, normalizedEmail) }.getOrDefault(true)
                                    AuthResult.Error(
                                        if (emailExists) {
                                            signInAuthErrorMessage(invalidCredentialsError)
                                        } else {
                                            AuthMessages.NO_ACCOUNT_FOUND
                                        }
                                    )
                                } catch (networkError: FirebaseNetworkException) {
                                    AuthResult.Error(AuthMessages.NETWORK_ERROR)
                                } catch (authError: FirebaseAuthException) {
                                    AuthResult.Error(signInAuthErrorMessage(authError))
                                } catch (signInError: Exception) {
                                    AuthResult.Error(AuthMessages.SIGN_IN_ACCOUNT_FAILED)
                                }
                            }
                            when (loginResult) {
                                is AuthResult.Error -> {
                                    error = loginResult.message
                                }
                                is AuthResult.Success -> {
                                    error = null
                                    selectedPhotoUri = null
                                    onSignedIn(loginResult.userId)
                                }
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.Accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isRegisterMode) {
                        stringResource(R.string.auth_create_account_title)
                    } else {
                        stringResource(R.string.auth_sign_in_title)
                    }
                )
            }
            TextButton(
                onClick = {
                    isRegisterMode = !isRegisterMode
                    if (!isRegisterMode) {
                        bio = ""
                        selectedPhotoUri = null
                    }
                    confirmPassword = ""
                    isPasswordVisible = false
                    isConfirmPasswordVisible = false
                    hasPasswordFieldBeenFocused = false
                    error = null
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isRegisterMode) {
                        stringResource(R.string.auth_already_have_account)
                    } else {
                        stringResource(R.string.auth_no_account_create_one)
                    },
                    color = NightLifeStyle.Cyan
                )
            }
            if (!isRegisterMode) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        error = null
                        googleSignInClient.signOut()
                            .addOnCompleteListener {
                                googleSignInLauncher.launch(googleSignInClient.signInIntent)
                            }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.AccentDeep),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.auth_continue_google))
                }
            }
        }
    }

    @Composable
    private fun nightlifeAuthTextFieldColors() = OutlinedTextFieldDefaults.colors(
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
    private fun nightlifeAuthSwitchColors() = SwitchDefaults.colors(
        checkedThumbColor = NightLifeStyle.Cyan,
        checkedTrackColor = NightLifeStyle.AccentDeep,
        uncheckedThumbColor = NightLifeStyle.NavInactive,
        uncheckedTrackColor = NightLifeStyle.MutedSurface,
        uncheckedBorderColor = NightLifeStyle.TextSecondary
    )

    private fun uuidFromFirebaseUserId(firebaseUserId: String): String {
        return UUID.nameUUIDFromBytes(firebaseUserId.toByteArray()).toString()
    }

    private suspend fun restoreSessionUserId(user: FirebaseUser?): String? {
        if (user == null) return null
        // FirebaseAuth.currentUser being non-null is enough to restore local session state.
        // Token fetch can race right after sign-in and briefly fail, which forced a second sign-in.
        return uuidFromFirebaseUserId(user.uid)
    }

    private fun isValidEmailAddress(email: String): Boolean {
        return email.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }

    private fun isValidRegistrationPassword(password: String): Boolean {
        return password.length >= 8 &&
            password.any { it.isDigit() } &&
            password.any { !it.isLetterOrDigit() }
    }

    private fun isEmailRegistered(
        firestore: FirebaseFirestore,
        normalizedEmail: String
    ): Boolean {
        return Tasks.await(
            firestore.collection(FirestoreCollections.USERS)
                .whereEqualTo(FirestoreFields.EMAIL, normalizedEmail)
                .limit(1)
                .get()
        ).documents.isNotEmpty()
    }

    private fun signInAuthErrorMessage(authError: FirebaseAuthException): String {
        return when (authError.errorCode) {
            FirebaseAuthErrorCodes.INVALID_EMAIL -> AuthMessages.INVALID_EMAIL_ADDRESS
            FirebaseAuthErrorCodes.USER_NOT_FOUND -> AuthMessages.NO_ACCOUNT_FOUND
            FirebaseAuthErrorCodes.USER_DISABLED -> AuthMessages.ACCOUNT_DISABLED
            FirebaseAuthErrorCodes.WRONG_PASSWORD,
            FirebaseAuthErrorCodes.INVALID_CREDENTIAL -> AuthMessages.INCORRECT_EMAIL_OR_PASSWORD
            else -> AuthMessages.SIGN_IN_ACCOUNT_FAILED
        }
    }

    private fun registrationAuthErrorMessage(authError: FirebaseAuthException): String {
        return when (authError.errorCode) {
            FirebaseAuthErrorCodes.INVALID_EMAIL -> AuthMessages.INVALID_EMAIL_ADDRESS
            FirebaseAuthErrorCodes.INVALID_CREDENTIAL -> AuthMessages.CREATE_ACCOUNT_FAILED
            else -> AuthMessages.CREATE_ACCOUNT_FAILED
        }
    }

    private fun buildGoogleSignInClient(context: android.content.Context): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    private fun googleSignInApiExceptionMessage(statusCode: Int): String {
        return when (statusCode) {
            GoogleSignInStatusCodes.SIGN_IN_CANCELLED,
            CommonStatusCodes.CANCELED -> AuthMessages.GOOGLE_SIGN_IN_CANCELLED
            ConnectionResult.DEVELOPER_ERROR -> AuthMessages.GOOGLE_SIGN_IN_CONFIGURATION_ERROR
            CommonStatusCodes.NETWORK_ERROR -> AuthMessages.NETWORK_ERROR
            GoogleSignInStatusCodes.SIGN_IN_FAILED -> AuthMessages.GOOGLE_SIGN_IN_FAILED
            else -> "${AuthMessages.GOOGLE_SIGN_IN_FAILED} (code $statusCode)."
        }
    }

    private suspend fun signInWithGoogleResult(
        result: ActivityResult,
        firebaseAuth: FirebaseAuth,
        firestore: FirebaseFirestore
    ): AuthResult {
        val data = result.data
            ?: return AuthResult.Error(AuthMessages.GOOGLE_SIGN_IN_CANCELLED)
        val account = try {
            GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
        } catch (apiException: ApiException) {
            return AuthResult.Error(googleSignInApiExceptionMessage(apiException.statusCode))
        } ?: return AuthResult.Error(AuthMessages.NO_GOOGLE_ACCOUNT_SELECTED)

        return try {
            val idToken = account.idToken
                ?: return AuthResult.Error(AuthMessages.MISSING_GOOGLE_SIGN_IN_TOKEN)
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            Tasks.await(firebaseAuth.signInWithCredential(credential))
            val firebaseUserId = firebaseAuth.currentUser?.uid
                ?: return AuthResult.Error(AuthMessages.NO_FIREBASE_USER_FOUND)
            val now = System.currentTimeMillis()
            val localUserId = uuidFromFirebaseUserId(firebaseUserId)
            val existingDoc = runCatching {
                Tasks.await(firestore.collection(FirestoreCollections.USERS).document(firebaseUserId).get())
            }.getOrNull()
            val existingEmail = existingDoc?.getString(FirestoreFields.EMAIL)
            val existingDisplayName = existingDoc?.getString(FirestoreFields.DISPLAY_NAME)
            val existingBio = existingDoc?.getString(FirestoreFields.BIO)
            val existingAvatarUrl = existingDoc?.getString(FirestoreFields.AVATAR_URL)
            val existingIsPrivate = existingDoc?.getBoolean(FirestoreFields.IS_PRIVATE) ?: true
            val existingUserType = existingDoc?.getString(FirestoreFields.USER_TYPE) ?: AuthDefaults.STANDARD_USER_TYPE
            val existingCreatedAt = existingDoc?.getLong(FirestoreFields.CREATED_AT)
            val email = firebaseAuth.currentUser?.email ?: existingEmail
            if (email.isNullOrBlank()) {
                return AuthResult.Error(AuthMessages.GOOGLE_ACCOUNT_EMAIL_MISSING)
            }
            val displayName = firebaseAuth.currentUser?.displayName ?: existingDisplayName
            val avatarUrl = firebaseAuth.currentUser?.photoUrl?.toString() ?: existingAvatarUrl
            runCatching {
                Tasks.await(
                    firestore.collection(FirestoreCollections.USERS)
                        .document(firebaseUserId)
                        .set(
                            mapOf(
                                FirestoreFields.FIREBASE_UID to firebaseUserId,
                                FirestoreFields.LOCAL_USER_ID to localUserId,
                                FirestoreFields.EMAIL to email,
                                FirestoreFields.DISPLAY_NAME to displayName,
                                FirestoreFields.BIO to existingBio,
                                FirestoreFields.AVATAR_URL to avatarUrl,
                                FirestoreFields.IS_PRIVATE to existingIsPrivate,
                                FirestoreFields.USER_TYPE to existingUserType,
                                FirestoreFields.CREATED_AT to (existingCreatedAt ?: now),
                                FirestoreFields.UPDATED_AT to now
                            ),
                            SetOptions.merge()
                        )
                )
            }
            AuthResult.Success(localUserId)
        } catch (googleSignInError: Exception) {
            AuthResult.Error(googleSignInError.message ?: AuthMessages.GOOGLE_SIGN_IN_FAILED)
        }
    }

    private sealed interface AuthResult {
        data class Success(val userId: String) : AuthResult
        data class Error(val message: String) : AuthResult
    }

    private fun uploadAuthAvatarToStorage(
        firebaseStorage: FirebaseStorage,
        photoBytes: ByteArray,
        firebaseUserId: String
    ): String? {
        return try {
            val remotePath = "${AuthAvatarStorageConfig.STORAGE_FOLDER}/$firebaseUserId/" +
                "${AuthAvatarStorageConfig.STORAGE_FILE_PREFIX}${System.currentTimeMillis()}${AuthAvatarStorageConfig.STORAGE_IMAGE_EXTENSION}"
            val avatarStorageReference = firebaseStorage.reference.child(remotePath)
            Tasks.await(avatarStorageReference.putBytes(photoBytes))
            Tasks.await(avatarStorageReference.downloadUrl).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun readUriBytes(
        context: android.content.Context,
        sourceUri: Uri
    ): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
        }.getOrNull()
    }

    private suspend fun updateUserSettings(
        localUserId: String,
        displayName: String?,
        bio: String?,
        isPrivate: Boolean,
        newProfilePhotoBytes: ByteArray?
    ): Boolean {
        val nightlifeApplication = application as? NightlifeApplication
        val now = System.currentTimeMillis()
        val firebaseUserId = FirebaseAuth.getInstance().currentUser?.uid
        val firestore = FirebaseFirestore.getInstance()
        val currentDoc = runCatching {
            if (!firebaseUserId.isNullOrBlank()) {
                Tasks.await(firestore.collection(FirestoreCollections.USERS).document(firebaseUserId).get())
            } else {
                Tasks.await(
                    firestore.collection(FirestoreCollections.USERS)
                        .whereEqualTo(FirestoreFields.LOCAL_USER_ID, localUserId)
                        .limit(1)
                        .get()
                ).documents.firstOrNull()
            }
        }.getOrNull()
        val existingAvatarUrl = currentDoc?.getString(FirestoreFields.AVATAR_URL)
        val avatarUrl = if (newProfilePhotoBytes != null && !firebaseUserId.isNullOrBlank()) {
            uploadAuthAvatarToStorage(
                firebaseStorage = FirebaseStorage.getInstance(),
                photoBytes = newProfilePhotoBytes,
                firebaseUserId = firebaseUserId
            ) ?: existingAvatarUrl
        } else {
            existingAvatarUrl
        }

        val firestoreUpdated = runCatching {
            val userDocuments = Tasks.await(
                firestore
                    .collection(FirestoreCollections.USERS)
                    .whereEqualTo(FirestoreFields.LOCAL_USER_ID, localUserId)
                    .limit(1)
                    .get()
            ).documents
            val userDocumentReference = userDocuments.firstOrNull()?.reference ?: firebaseUserId?.let {
                firestore.collection(FirestoreCollections.USERS).document(it)
            }
            userDocumentReference?.let {
                Tasks.await(
                    it.set(
                        mapOf(
                            FirestoreFields.LOCAL_USER_ID to localUserId,
                            FirestoreFields.DISPLAY_NAME to displayName,
                            FirestoreFields.BIO to bio,
                            FirestoreFields.AVATAR_URL to avatarUrl,
                            FirestoreFields.IS_PRIVATE to isPrivate,
                            FirestoreFields.UPDATED_AT to now
                        ),
                        SetOptions.merge()
                    )
                )
            }
            true
        }.getOrDefault(false)

        // Room cache update is best-effort and isolated from sign-in/profile correctness.
        runCatching {
            val existingLocal = nightlifeApplication?.userRepository?.getUserById(localUserId) ?: return@runCatching
            nightlifeApplication.userRepository.updateUser(
                existingLocal.copy(
                    displayName = displayName,
                    bio = bio,
                    avatarUrl = avatarUrl,
                    isPrivate = isPrivate,
                    updatedAt = now
                )
            )
        }

        return firestoreUpdated
    }
}

internal fun mergeFriendIdentityIds(
    outgoingFriendIds: List<String>,
    incomingFriendIds: List<String>,
    acceptedRequestTargets: List<String>,
    acceptedRequestSources: List<String>
): List<String> {
    return (
        outgoingFriendIds +
            incomingFriendIds +
            acceptedRequestTargets +
            acceptedRequestSources
        )
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}
