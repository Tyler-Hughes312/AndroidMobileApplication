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

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import com.yourapp.database.NightlifeApplication
import kotlinx.coroutines.withContext
import com.yourapp.model.Bar
import com.yourapp.model.ChatMessage
import com.yourapp.model.ChatParticipant
import com.yourapp.model.ChatThread
import com.yourapp.model.Friend
import com.yourapp.model.Friendship
import com.yourapp.model.Photo
import com.yourapp.model.ProfilePost
import com.yourapp.model.TicketListing
import com.yourapp.model.User
import com.yourapp.model.Venue
import com.yourapp.repository.UserRepository
import com.yourapp.ui.theme.AndroidNightlifeAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
        runBlocking(Dispatchers.IO) {
            clearAndInsertSampleData()
        }
        setContent {
            AndroidNightlifeAppTheme(dynamicColor = false) {
                AppDataProvider {
                    val appData = LocalAppData.current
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

                    var currentPage by remember { mutableStateOf(0) }
                    var selectedChatThreadId by remember { mutableStateOf<Long?>(null) }
                    var showFriendsFeed by remember { mutableStateOf(false) }
                    var selectedProfileSubScreen by remember { mutableStateOf<ProfileSubScreen>(ProfileSubScreen.None) }
                    var selectedProfileUserId by remember(currentUserId) { mutableStateOf(currentUserId) }

                    when (currentPage) {
                    0 -> {
                        if (showFriendsFeed) {
                            NightLifeFriendsFeedScreen(onBack = { showFriendsFeed = false })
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
                        onNavigateToProfile = {
                            currentPage = 4
                            selectedProfileSubScreen = ProfileSubScreen.None
                            selectedProfileUserId = currentUserId
                        }
                    )
                    4 -> when (val subScreen = selectedProfileSubScreen) {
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
                            onNavigateToStore = {
                                currentPage = 3
                                selectedProfileSubScreen = ProfileSubScreen.None
                                selectedProfileUserId = currentUserId
                            },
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
            }
        }
    }

    /**
     * Loads user, venues, and friends from the database and provides them via LocalAppData
     * so any child composable can read with: LocalAppData.current
     */
    @Composable
    private fun AppDataProvider(content: @Composable () -> Unit) {
        var appData by remember { mutableStateOf(AppData.empty) }
        val context = LocalContext.current
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                val app = context.applicationContext as? NightlifeApplication ?: return@withContext
                try {
                    val users = app.userRepository.getAllUsers()
                    val currentUser = users.firstOrNull()
                    val venues = app.venueRepository.getAll()
                    val ticketListings = app.ticketListingRepository.getAll()
                    val friends = if (currentUser != null) {
                        app.friendshipRepository.getByUserId(currentUser.id.toString())
                            .mapNotNull { f ->
                                val friendId = if (f.userId == currentUser.id.toString()) f.friendId else f.userId
                                app.userRepository.getUserById(friendId)
                            }
                    } else emptyList()
                    val myTickets = if (currentUser != null) {
                        app.ticketRepository.getByUserId(currentUser.id.toString())
                    } else {
                        emptyList()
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

    /**
     * Clears users, venues, and friendships then inserts sample data.
     * Runs on IO before setContent so the DB is ready when the UI loads.
     */
    private suspend fun clearAndInsertSampleData() {
        val app = application as? NightlifeApplication ?: return
        try {
            app.ticketListingRepository.deleteAll()
            app.ticketRepository.deleteAll()
            app.friendshipRepository.deleteAll()
            app.venueRepository.deleteAll()
            app.userRepository.deleteAll()

            val now = System.currentTimeMillis()
            val userRepo = app.userRepository
            val sampleUserId = UUID.randomUUID()
            userRepo.addUser(
                User(
                    id = sampleUserId,
                    email = "sample@example.com",
                    passwordHash = "",
                    displayName = "Sample User",
                    isPrivate = false,
                    userType = "standard",
                    createdAt = now,
                    updatedAt = now
                )
            )
            val friendUserId = UUID.randomUUID()
            userRepo.addUser(
                User(
                    id = friendUserId,
                    email = "alex@example.com",
                    passwordHash = "",
                    displayName = "Alex",
                    isPrivate = false,
                    userType = "standard",
                    createdAt = now,
                    updatedAt = now
                )
            )
            // NYC venues
            app.venueRepository.add(
                Venue(
                    id = "venue_the_dl",
                    name = "The DL",
                    latitude = 40.7202,
                    longitude = -73.9888,
                    address = "95 Delancey St, New York, NY 10002",
                    type = "Club"
                )
            )
            app.venueRepository.add(
                Venue(
                    id = "venue_marquee",
                    name = "Marquee New York",
                    latitude = 40.7505,
                    longitude = -74.0044,
                    address = "289 10th Ave, New York, NY 10001",
                    type = "Club"
                )
            )
            app.venueRepository.add(
                Venue(
                    id = "venue_lavo",
                    name = "Lavo Nightclub",
                    latitude = 40.7630,
                    longitude = -73.9715,
                    address = "39 E 58th St, New York, NY 10022",
                    type = "Club"
                )
            )
            app.venueRepository.add(
                Venue(
                    id = "venue_webster_hall",
                    name = "Webster Hall",
                    latitude = 40.7317,
                    longitude = -73.9891,
                    address = "125 E 11th St, New York, NY 10003",
                    type = "Club"
                )
            )
            app.venueRepository.add(
                Venue(
                    id = "venue_night_owl",
                    name = "The Night Owl",
                    latitude = 37.7749,
                    longitude = -122.4194,
                    address = "123 Main St",
                    type = "Bar",
                    fetchedAtLat = null,
                    fetchedAtLng = null
                )
            )
            app.friendshipRepository.add(
                Friendship(
                    userId = sampleUserId.toString(),
                    friendId = friendUserId.toString(),
                    createdAt = now
                )
            )
            app.ticketListingRepository.add(
                TicketListing(
                    sellerId = friendUserId.toString(),
                    eventId = null,
                    eventName = "Midnight Rooftop Party",
                    venue = "The Night Owl",
                    eventDate = now + 86_400_000L,
                    price = 45.0,
                    qtyAvailable = 3,
                    createdAt = now
                )
            )
            app.ticketListingRepository.add(
                TicketListing(
                    sellerId = sampleUserId.toString(),
                    eventId = null,
                    eventName = "Downtown DJ Night",
                    venue = "Neon District Club",
                    eventDate = now + 172_800_000L,
                    price = 32.5,
                    qtyAvailable = 5,
                    createdAt = now + 1
                )
            )
            app.profilePostRepository.add(
                ProfilePost(
                    userId = sampleUserId.toString(),
                    caption = "First sample profile post",
                    createdAt = now
                )
            )
            val sampleProfilePostId = app.profilePostRepository
                .getByUserId(sampleUserId.toString())
                .firstOrNull()
                ?.id
            if (sampleProfilePostId != null) {
                app.photoRepository.add(
                    Photo(
                        userId = sampleUserId.toString(),
                        url = "https://example.com/photos/sample-post-1.jpg",
                        thumbnailUrl = "https://example.com/photos/sample-post-1-thumb.jpg",
                        profilePostId = sampleProfilePostId,
                        createdAt = now
                    )
                )
                app.photoRepository.add(
                    Photo(
                        userId = sampleUserId.toString(),
                        url = "https://example.com/photos/sample-post-2.jpg",
                        thumbnailUrl = "https://example.com/photos/sample-post-2-thumb.jpg",
                        profilePostId = sampleProfilePostId,
                        createdAt = now + 1
                    )
                )
            }
            val thread = ChatThread(createdAt = now, updatedAt = now)
            val threadId = app.chatThreadRepository.add(thread)
            app.chatParticipantRepository.add(
                ChatParticipant(threadId = threadId, userId = sampleUserId.toString(), joinedAt = now)
            )
            app.chatParticipantRepository.add(
                ChatParticipant(threadId = threadId, userId = friendUserId.toString(), joinedAt = now)
            )
            app.chatMessageRepository.add(
                ChatMessage(
                    threadId = threadId,
                    senderId = sampleUserId.toString(),
                    recipientId = friendUserId.toString(),
                    text = "Hey, want to go out tonight?",
                    createdAt = now,
                    readAt = null
                )
            )
            app.chatMessageRepository.add(
                ChatMessage(
                    threadId = threadId,
                    senderId = friendUserId.toString(),
                    recipientId = sampleUserId.toString(),
                    text = "Sure! Where to?",
                    createdAt = now + 1,
                    readAt = null
                )
            )
            app.chatMessageRepository.add(
                ChatMessage(
                    threadId = threadId,
                    senderId = sampleUserId.toString(),
                    recipientId = friendUserId.toString(),
                    text = "The Night Owl?",
                    createdAt = now + 2,
                    readAt = null
                )
            )
        } catch (_: Exception) { }
    }
}
