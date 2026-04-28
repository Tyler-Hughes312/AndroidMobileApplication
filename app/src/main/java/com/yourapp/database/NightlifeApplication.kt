package com.yourapp.database

// -------- AI usage (prompts) --------
// Prompt: "Connect to an SQLite database... using the structure of the user database with MVVM already created."
//         → Application builds nightlife_db and exposes all repositories.
// Prompt: "where can i find the user database" → Log in onCreate with getDatabasePath("nightlife_db").absolutePath.
// Prompt: "Agent 2 - pass PhotoDao into ProfilePostRepository constructor for profile post cover loading."
// Prompt: "Agent 4 - expose profilePostRepository and photoRepository for ProfileViewModelFactory/profile screen wiring."

import android.app.Application
import android.content.pm.PackageManager
import android.util.Log
import androidx.room.Room
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.net.PlacesClient
import com.yourapp.repository.AchievementRepository
import com.yourapp.repository.ActivityRepository
import com.yourapp.repository.ChatMessageRepository
import com.yourapp.repository.ChatParticipantRepository
import com.yourapp.repository.ChatThreadRepository
import com.yourapp.repository.EventRepository
import com.yourapp.repository.FriendRequestRepository
import com.yourapp.repository.FriendshipRepository
import com.yourapp.repository.GoingRepository
import com.yourapp.repository.NotificationRepository
import com.yourapp.repository.PhotoRepository
import com.yourapp.repository.ProfilePostRepository
import com.yourapp.repository.ReportRepository
import com.yourapp.repository.TicketListingRepository
import com.yourapp.repository.TicketRepository
import com.yourapp.repository.TransactionRepository
import com.yourapp.repository.UserAchievementRepository
import com.yourapp.repository.UserRepository
import com.yourapp.repository.VenueCacheRepository
import com.yourapp.repository.VenuePhotoRepository
import com.yourapp.repository.VenueRepository

class NightlifeApplication : Application() {

    val database: AppDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "nightlife_db"
        ).fallbackToDestructiveMigration()
            .build()
    }

    lateinit var placesClient: PlacesClient

    fun placesClientOrNull(): PlacesClient? =
        if (::placesClient.isInitialized) placesClient else null

    override fun onCreate() {
        super.onCreate()
        val dbPath = applicationContext.getDatabasePath("nightlife_db").absolutePath
        Log.i("NightlifeApp", "Database file: $dbPath")

        // Initialize Places SDK
        val apiKey = applicationContext.packageManager
            .getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            .metaData.getString("com.google.android.geo.API_KEY") ?: ""
        
        if (apiKey.isNotEmpty() && apiKey != "YOUR_API_KEY_HERE") {
            Places.initialize(applicationContext, apiKey)
            placesClient = Places.createClient(this)
        }
    }

    val userRepository: UserRepository by lazy { UserRepository(database.userDao()) }
    val venueRepository: VenueRepository by lazy { 
        VenueRepository(
            database.venueDao(), 
            if (::placesClient.isInitialized) placesClient else null
        ) 
    }
    val venueCacheRepository: VenueCacheRepository by lazy { VenueCacheRepository() }
    val friendshipRepository: FriendshipRepository by lazy { FriendshipRepository(database.friendshipDao()) }
    val friendRequestRepository: FriendRequestRepository by lazy { FriendRequestRepository(database.friendRequestDao()) }
    val activityRepository: ActivityRepository by lazy { ActivityRepository(database.activityDao()) }
    val goingRepository: GoingRepository by lazy { GoingRepository(database.goingDao()) }
    val eventRepository: EventRepository by lazy { EventRepository(database.eventDao()) }
    val ticketRepository: TicketRepository by lazy { TicketRepository(database.ticketDao()) }
    val ticketListingRepository: TicketListingRepository by lazy { TicketListingRepository(database.ticketListingDao()) }
    val transactionRepository: TransactionRepository by lazy { TransactionRepository(database.transactionDao()) }
    val chatThreadRepository: ChatThreadRepository by lazy { ChatThreadRepository(database.chatThreadDao()) }
    val chatParticipantRepository: ChatParticipantRepository by lazy { ChatParticipantRepository(database.chatParticipantDao()) }
    val chatMessageRepository: ChatMessageRepository by lazy { ChatMessageRepository(database.chatMessageDao()) }
    // Repositories below support profile screen data loading.
    val profilePostRepository: ProfilePostRepository by lazy {
        ProfilePostRepository(database.profilePostDao(), database.photoDao())
    }
    val photoRepository: PhotoRepository by lazy { PhotoRepository(database.photoDao()) }
    val venuePhotoRepository: VenuePhotoRepository by lazy { VenuePhotoRepository(database.venuePhotoDao()) }
    val achievementRepository: AchievementRepository by lazy { AchievementRepository(database.achievementDao()) }
    val userAchievementRepository: UserAchievementRepository by lazy { UserAchievementRepository(database.userAchievementDao()) }
    val notificationRepository: NotificationRepository by lazy { NotificationRepository(database.notificationDao()) }
    val reportRepository: ReportRepository by lazy { ReportRepository(database.reportDao()) }
}
