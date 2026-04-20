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

import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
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
import com.yourapp.model.ChatMessage
import com.yourapp.model.ChatParticipant
import com.yourapp.model.ChatThread
import com.yourapp.model.Friend
import com.yourapp.model.Friendship
import com.yourapp.model.User
import kotlinx.coroutines.withContext
import com.yourapp.ui.theme.AndroidNightlifeAppTheme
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

        // Remove legacy demo users if they exist. No sample data is inserted anymore.
        lifecycleScope.launch(Dispatchers.IO) {
            removeLegacySampleUsers()
        }

        setContent {
            AndroidNightlifeAppTheme(dynamicColor = false) {
                var signedInUserId by remember { mutableStateOf<String?>(null) }
                var currentPage by remember { mutableStateOf(0) }
                var selectedChatThreadId by remember { mutableStateOf<Long?>(null) }
                var showFriendsFeed by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }
                var isSavingSettings by remember { mutableStateOf(false) }
                var settingsRefreshKey by remember { mutableStateOf(0) }
                var selectedProfileSubScreen by remember { mutableStateOf<ProfileSubScreen>(ProfileSubScreen.None) }
                var selectedBarVenueId by remember { mutableStateOf<String?>(null) }

                if (signedInUserId == null) {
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
                    val selectedBarVenue = appData.venues.firstOrNull { it.id == selectedBarVenueId }
                    val barsFromDb = appData.venues.mapIndexed { i, v ->
                        Bar(
                            id = i,
                            name = v.name,
                            imageRes = R.drawable.map_placeholder,
                            rating = 0.0,
                            distance = v.address ?: "",
                            tags = listOf(v.type),
                            status = ""
                        )
                    }
                    val friendsFromDb = appData.friends.mapIndexed { i, u ->
                        Friend(
                            id = i,
                            name = u.displayName ?: u.email.substringBefore("@"),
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
                            onSaveProfile = { displayName, bio, isPrivate, newProfilePhotoUri ->
                                val userId = currentUserId ?: return@NightLifeSettingsScreen
                                scope.launch {
                                    isSavingSettings = true
                                    val updated = withContext(Dispatchers.IO) {
                                        updateUserSettings(
                                            localUserId = userId,
                                            displayName = displayName,
                                            bio = bio,
                                            isPrivate = isPrivate,
                                            newProfilePhotoUri = newProfilePhotoUri
                                        )
                                    }
                                    isSavingSettings = false
                                    if (updated) settingsRefreshKey += 1
                                }
                            },
                            onLogout = {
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
                                onBack = { showFriendsFeed = false }
                            )
                        } else {
                            NightLifeHomeScreen(
                                mockBars = bars,
                                mockFriends = friends,
                                mapImageRes = R.drawable.map_placeholder,
                                currentPage = currentPage,
                                onNavigateToHome = { },
                                onNavigateToChats = { currentPage = 1; showFriendsFeed = false; selectedProfileSubScreen = ProfileSubScreen.None },
                                onNavigateToFriendsFeed = { showFriendsFeed = true },
                                onNavigateToMap = { currentPage = 2; showFriendsFeed = false; selectedProfileSubScreen = ProfileSubScreen.None },
                                onNavigateToStore = { currentPage = 3; showFriendsFeed = false; selectedProfileSubScreen = ProfileSubScreen.None },
                                onOpenSettings = { showSettings = true },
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
                        venues = appData.venues,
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

                    if (selectedBarVenue != null) {
                        BarDetailsBottomSheet(
                            venue = selectedBarVenue,
                            onDismiss = { selectedBarVenueId = null },
                            onOpenTickets = {
                                selectedBarVenueId = null
                                currentPage = 3
                                showFriendsFeed = false
                                selectedProfileSubScreen = ProfileSubScreen.None
                            }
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
                val app = context.applicationContext as? NightlifeApplication ?: return@withContext
                try {
                    val firestore = FirebaseFirestore.getInstance()
                    val currentUser = if (!activeUserId.isNullOrBlank()) {
                        val localCurrent = app.userRepository.getUserById(activeUserId)
                        val remoteCurrentDoc = runCatching {
                            Tasks.await(
                                firestore.collection("users")
                                    .whereEqualTo("localUserId", activeUserId)
                                    .limit(1)
                                    .get()
                            ).documents.firstOrNull()
                        }.getOrNull()

                        val syncedCurrent = remoteCurrentDoc?.let { doc ->
                            val mapped = mapFirestoreUserToLocalUser(doc, activeUserId)
                            if (mapped != null) {
                                val existingById = app.userRepository.getUserById(mapped.id.toString())
                                if (existingById == null) app.userRepository.addUser(mapped)
                                else app.userRepository.updateUser(
                                    existingById.copy(
                                        email = mapped.email,
                                        displayName = mapped.displayName ?: existingById.displayName,
                                        bio = mapped.bio ?: existingById.bio,
                                        avatarUrl = mapped.avatarUrl ?: existingById.avatarUrl,
                                        updatedAt = mapped.updatedAt ?: System.currentTimeMillis()
                                    )
                                )
                            }
                            mapped
                        }

                        syncedCurrent ?: localCurrent
                    } else {
                        null
                    }
                    // Firebase-first fetches also hydrate Room cache for quick subsequent reads.
                    val venues = app.venueRepository.getAll()
                    val ticketListings = app.ticketListingRepository.getAll()
                    val friends = if (currentUser != null) {
                        val firebaseFriendships = runCatching {
                            Tasks.await(
                                firestore.collection("friendships")
                                    .whereEqualTo("userId", currentUser.id.toString())
                                    .get()
                            ).documents
                        }.getOrDefault(emptyList())

                        firebaseFriendships.forEach { doc ->
                            val friendId = doc.getString("friendId") ?: return@forEach
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                            app.friendshipRepository.add(
                                Friendship(
                                    userId = currentUser.id.toString(),
                                    friendId = friendId,
                                    createdAt = createdAt
                                )
                            )
                        }

                        val friendIds = firebaseFriendships.mapNotNull { it.getString("friendId") }
                        friendIds.mapNotNull { friendId ->
                            val localFriend = app.userRepository.getUserById(friendId)
                            if (localFriend != null) {
                                localFriend
                            } else {
                                val remoteFriendDoc = runCatching {
                                    Tasks.await(
                                        firestore.collection("users")
                                            .whereEqualTo("localUserId", friendId)
                                            .limit(1)
                                            .get()
                                    ).documents.firstOrNull()
                                }.getOrNull()
                                val mapped = remoteFriendDoc?.let { mapFirestoreUserToLocalUser(it, friendId) }
                                if (mapped != null) {
                                    app.userRepository.addUser(mapped)
                                }
                                mapped
                            }
                        }
                    } else emptyList()
                    val myTickets = if (currentUser != null) {
                        app.ticketRepository.getByUserId(currentUser.id.toString())
                    } else {
                        emptyList()
                    }
                    if (currentUser != null) {
                        // Keep "where users are going" in sync even if UI reads it later from Room.
                        app.goingRepository.getByUserId(currentUser.id.toString())
                    }
                    appData = AppData(
                        currentUser = currentUser,
                        venues = venues,
                        friends = friends,
                        ticketListings = ticketListings,
                        myTickets = myTickets
                    )
                } catch (_: Exception) { }
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalAppData provides appData, content = content)
    }

    private fun mapFirestoreUserToLocalUser(
        doc: com.google.firebase.firestore.DocumentSnapshot,
        fallbackLocalUserId: String
    ): User? {
        val localUserId = doc.getString("localUserId") ?: fallbackLocalUserId
        val email = doc.getString("email") ?: return null
        val displayName = doc.getString("displayName")
        val bio = doc.getString("bio")
        val avatarUrl = doc.getString("avatarUrl")
        val isPrivate = doc.getBoolean("isPrivate") ?: false
        val userType = doc.getString("userType") ?: "standard"
        val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        val updatedAt = doc.getLong("updatedAt")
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

    @Composable
    private fun NightLifeAuthScreen(
        onSignedIn: (String) -> Unit
    ) {
        val context = LocalContext.current
        val app = LocalContext.current.applicationContext as NightlifeApplication
        val firebaseAuth = FirebaseAuth.getInstance()
        val firestore = FirebaseFirestore.getInstance()
        val firebaseStorage = FirebaseStorage.getInstance()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        var isRegisterMode by remember { mutableStateOf(false) }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var displayName by remember { mutableStateOf("") }
        var bio by remember { mutableStateOf("") }
        var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        val imagePickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            selectedPhotoUri = uri
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = if (isRegisterMode) "Create account" else "Sign in",
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth()
            )
            if (isRegisterMode) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display name (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { imagePickerLauncher.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (selectedPhotoUri == null) "Add profile photo" else "Change profile photo")
                }
                if (selectedPhotoUri != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Profile photo selected")
                }
            }
            error?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = it)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = {
                    val normalizedEmail = email.trim().lowercase()
                    val typedPassword = password
                    if (normalizedEmail.isBlank() || typedPassword.isBlank()) {
                        error = "Email and password are required."
                        return@Button
                    }
                    if (typedPassword.length < 6) {
                        error = "Password must be at least 6 characters."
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
                                    val firebaseUid = firebaseAuth.currentUser?.uid
                                        ?: return@withContext AuthResult.Error("Account created but no Firebase user found.")
                                    val localUserId = uuidFromFirebaseUid(firebaseUid)
                                    val now = System.currentTimeMillis()
                                    val normalizedDisplayName = displayName.trim().takeIf { it.isNotBlank() }
                                    val normalizedBio = bio.trim().takeIf { it.isNotBlank() }
                                    val avatarUrl = selectedPhotoUri?.let { uri ->
                                        uploadAuthAvatarToStorage(
                                            context = context,
                                            firebaseStorage = firebaseStorage,
                                            sourceUri = uri,
                                            firebaseUid = firebaseUid
                                        )
                                    }
                                    try {
                                        Tasks.await(
                                            firestore.collection("users")
                                                .document(firebaseUid)
                                                .set(
                                                    mapOf(
                                                        "firebaseUid" to firebaseUid,
                                                        "localUserId" to localUserId,
                                                        "email" to normalizedEmail,
                                                        "displayName" to normalizedDisplayName,
                                                        "bio" to normalizedBio,
                                                        "avatarUrl" to avatarUrl,
                                                        "isPrivate" to false,
                                                        "userType" to "standard",
                                                        "createdAt" to now,
                                                        "updatedAt" to now
                                                    )
                                                )
                                        )
                                    } catch (_: Exception) {
                                        // Firestore profile doc is best effort; auth is the source of truth.
                                    }

                                    val existing = app.userRepository.getUserById(localUserId)
                                    if (existing == null) {
                                        app.userRepository.addUser(
                                            User(
                                                id = localUserId,
                                                email = normalizedEmail,
                                                passwordHash = "firebase_auth",
                                                displayName = normalizedDisplayName,
                                                bio = normalizedBio,
                                                avatarUrl = avatarUrl,
                                                isPrivate = false,
                                                userType = "standard",
                                                createdAt = now,
                                                updatedAt = now
                                            )
                                        )
                                    } else {
                                        app.userRepository.updateUser(
                                            existing.copy(
                                                email = normalizedEmail,
                                                displayName = normalizedDisplayName ?: existing.displayName,
                                                bio = normalizedBio ?: existing.bio,
                                                avatarUrl = avatarUrl ?: existing.avatarUrl,
                                                updatedAt = now
                                            )
                                        )
                                    }
                                    AuthResult.Success(localUserId)
                                } catch (e: FirebaseAuthUserCollisionException) {
                                    AuthResult.Error("Email already in use.")
                                } catch (e: FirebaseAuthWeakPasswordException) {
                                    AuthResult.Error("Password is too weak.")
                                } catch (e: Exception) {
                                    AuthResult.Error(e.message ?: "Could not create account.")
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
                                    val firebaseUid = firebaseAuth.currentUser?.uid
                                        ?: return@withContext AuthResult.Error("No Firebase user found.")
                                    val localUserId = uuidFromFirebaseUid(firebaseUid)
                                    val now = System.currentTimeMillis()
                                    val userDoc = try {
                                        Tasks.await(
                                            firestore.collection("users")
                                                .document(firebaseUid)
                                                .get()
                                        )
                                    } catch (_: Exception) {
                                        null
                                    }
                                    val firestoreDisplayName = userDoc?.getString("displayName")
                                    val firestoreBio = userDoc?.getString("bio")
                                    val firestoreAvatarUrl = userDoc?.getString("avatarUrl")
                                    val firestoreIsPrivate = userDoc?.getBoolean("isPrivate") ?: false
                                    val firestoreUserType = userDoc?.getString("userType") ?: "standard"
                                    val firestoreEmail = userDoc?.getString("email") ?: normalizedEmail
                                    val existing = app.userRepository.getUserById(localUserId)
                                    if (existing == null) {
                                        app.userRepository.addUser(
                                            User(
                                                id = localUserId,
                                                email = firestoreEmail,
                                                passwordHash = "firebase_auth",
                                                displayName = firestoreDisplayName,
                                                bio = firestoreBio,
                                                avatarUrl = firestoreAvatarUrl,
                                                isPrivate = firestoreIsPrivate,
                                                userType = firestoreUserType,
                                                createdAt = now,
                                                updatedAt = now
                                            )
                                        )
                                    } else {
                                        app.userRepository.updateUser(
                                            existing.copy(
                                                email = firestoreEmail,
                                                displayName = firestoreDisplayName ?: existing.displayName,
                                                bio = firestoreBio ?: existing.bio,
                                                avatarUrl = firestoreAvatarUrl ?: existing.avatarUrl,
                                                isPrivate = firestoreIsPrivate,
                                                userType = firestoreUserType,
                                                updatedAt = now
                                            )
                                        )
                                    }
                                    AuthResult.Success(localUserId)
                                } catch (e: FirebaseAuthInvalidUserException) {
                                    val message = when (e.errorCode) {
                                        "ERROR_USER_NOT_FOUND" -> "No account found for that email."
                                        "ERROR_USER_DISABLED" -> "This account is disabled."
                                        else -> "Could not sign in to this account."
                                    }
                                    AuthResult.Error(message)
                                } catch (e: FirebaseAuthInvalidCredentialsException) {
                                    AuthResult.Error("Incorrect email or password.")
                                } catch (e: FirebaseNetworkException) {
                                    AuthResult.Error("Network error. Check internet and try again.")
                                } catch (e: Exception) {
                                    AuthResult.Error(e.message ?: "Sign-in failed.")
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
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isRegisterMode) "Create account" else "Sign in")
            }
            TextButton(
                onClick = {
                    isRegisterMode = !isRegisterMode
                    if (!isRegisterMode) {
                        bio = ""
                        selectedPhotoUri = null
                    }
                    error = null
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isRegisterMode) "Already have an account? Sign in"
                    else "No account? Create one"
                )
            }
        }
    }

    private suspend fun removeLegacySampleUsers() {
        val app = application as? NightlifeApplication ?: return
        try {
            val demoEmails = setOf("sample@example.com", "alex@example.com")
            app.userRepository.getAllUsers()
                .filter { it.email in demoEmails }
                .forEach { app.userRepository.deleteUser(it) }
        } catch (_: Exception) { }
    }

    private fun uuidFromFirebaseUid(firebaseUid: String): String {
        return UUID.nameUUIDFromBytes(firebaseUid.toByteArray()).toString()
    }

    private sealed interface AuthResult {
        data class Success(val userId: String) : AuthResult
        data class Error(val message: String) : AuthResult
    }

    private fun uploadAuthAvatarToStorage(
        context: android.content.Context,
        firebaseStorage: FirebaseStorage,
        sourceUri: Uri,
        firebaseUid: String
    ): String? {
        return try {
            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() } ?: return null
            val remotePath = "profile_photos/$firebaseUid/avatar_${System.currentTimeMillis()}.jpg"
            val ref = firebaseStorage.reference.child(remotePath)
            Tasks.await(ref.putBytes(bytes))
            Tasks.await(ref.downloadUrl).toString()
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun updateUserSettings(
        localUserId: String,
        displayName: String?,
        bio: String?,
        isPrivate: Boolean,
        newProfilePhotoUri: Uri?
    ): Boolean {
        val app = application as? NightlifeApplication ?: return false
        val existing = app.userRepository.getUserById(localUserId) ?: return false
        val now = System.currentTimeMillis()
        val firebaseUid = FirebaseAuth.getInstance().currentUser?.uid
        val avatarUrl = if (newProfilePhotoUri != null && !firebaseUid.isNullOrBlank()) {
            uploadAuthAvatarToStorage(
                context = this,
                firebaseStorage = FirebaseStorage.getInstance(),
                sourceUri = newProfilePhotoUri,
                firebaseUid = firebaseUid
            ) ?: existing.avatarUrl
        } else {
            existing.avatarUrl
        }
        val updatedUser = existing.copy(
            displayName = displayName,
            bio = bio,
            avatarUrl = avatarUrl,
            isPrivate = isPrivate,
            updatedAt = now
        )
        app.userRepository.updateUser(updatedUser)
        runCatching {
            val firestore = FirebaseFirestore.getInstance()
            val docs = Tasks.await(
                firestore
                    .collection("users")
                    .whereEqualTo("localUserId", localUserId)
                    .limit(1)
                    .get()
            ).documents
            val ref = docs.firstOrNull()?.reference ?: firebaseUid?.let {
                firestore.collection("users").document(it)
            }
            ref?.let {
                Tasks.await(
                    it.set(
                        mapOf(
                            "localUserId" to localUserId,
                            "displayName" to displayName,
                            "bio" to bio,
                            "avatarUrl" to avatarUrl,
                            "isPrivate" to isPrivate,
                            "updatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                )
            }
        }
        return true
    }
}
