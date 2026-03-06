package com.yourapp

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
import com.yourapp.model.Friendship
import com.yourapp.model.User
import com.yourapp.model.Venue
import com.yourapp.model.TicketListing
import com.yourapp.repository.UserRepository
import com.yourapp.ui.theme.AndroidNightlifeAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.util.UUID

class MainActivity : ComponentActivity() {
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
                            tags = listOf("Bar"),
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

                    var currentPage by remember { mutableStateOf(0) }
                    when (currentPage) {
                    0 -> NightLifeHomeScreen(
                        mockBars = bars,
                        mockFriends = friends,
                        mapImageRes = R.drawable.map_placeholder,
                        currentPage = currentPage,
                        onNavigateToHome = { },
                        onNavigateToChats = { currentPage = 1 },
                        onNavigateToMap = { currentPage = 2 },
                        onNavigateToStore = { currentPage = 3},
                        onNavigateToProfile = { currentPage = 4}
                    )
                    1 -> NightLifeChatScreen(
                        mockFriends = friends,
                        currentPage = currentPage,
                        onNavigateToHome = { currentPage = 0 },
                        onNavigateToChats = { },
                        onNavigateToMap = { currentPage = 2 },
                        onNavigateToStore = { currentPage = 3},
                        onNavigateToProfile = { currentPage = 4}
                    )
                    2 -> NightLifeMapScreen(
                        mockFriends = friends,
                        currentPage = currentPage,
                        onNavigateToHome = { currentPage = 0 },
                        onNavigateToChats = { currentPage = 1 },
                        onNavigateToMap = { },
                        onNavigateToStore = { currentPage = 3},
                        onNavigateToProfile = { currentPage = 4}
                    )
                    3 -> NightLifeStoreScreen(
                        mockFriends = friends,
                        currentPage = currentPage,
                        onNavigateToHome = { currentPage = 0 },
                        onNavigateToChats = { currentPage = 1 },
                        onNavigateToMap = { currentPage = 2 },
                        onNavigateToStore = { },
                        onNavigateToProfile = { currentPage = 4 }
                    )
                    4 -> NightLifeProfileScreen(
                        mockFriends = friends,
                        currentPage = currentPage,
                        onNavigateToHome = { currentPage = 0 },
                        onNavigateToChats = { currentPage = 1 },
                        onNavigateToMap = { currentPage = 2 },
                        onNavigateToStore = { currentPage = 3 },
                        onNavigateToProfile = { }
                    )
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
                    val friends = if (currentUser != null) {
                        app.friendshipRepository.getByUserId(currentUser.id.toString())
                            .mapNotNull { f ->
                                val friendId = if (f.userId == currentUser.id.toString()) f.friendId else f.userId
                                app.userRepository.getUserById(friendId)
                            }
                    } else emptyList()
                    val listings = app.ticketListingRepository.getAll()
                    val myTickets = if (currentUser != null) {
                        app.ticketRepository.getByUserId(currentUser.id.toString())
                    } else emptyList()
                    appData = AppData(
                        currentUser = currentUser,
                        venues = venues,
                        friends = friends,
                        ticketListings = listings,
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
            app.friendshipRepository.deleteAll()
            app.venueRepository.deleteAll()
            app.userRepository.deleteAll()
            app.ticketListingRepository.deleteAll()
            app.ticketRepository.deleteAll()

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
            app.venueRepository.add(
                Venue(
                    id = "venue_night_owl",
                    name = "The Night Owl",
                    latitude = 37.7749,
                    longitude = -122.4194,
                    address = "123 Main St",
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

            // Add sample ticket listings
            app.ticketListingRepository.add(
                TicketListing(
                    sellerId = friendUserId.toString(),
                    eventName = "Friday Night Fever",
                    venue = "The Night Owl",
                    price = 25.0,
                    qtyAvailable = 4,
                    createdAt = now
                )
            )
            app.ticketListingRepository.add(
                TicketListing(
                    sellerId = friendUserId.toString(),
                    eventName = "Techno Tuesday",
                    venue = "Pulse Club",
                    price = 15.0,
                    qtyAvailable = 2,
                    createdAt = now
                )
            )

        } catch (_: Exception) { }
    }
}
