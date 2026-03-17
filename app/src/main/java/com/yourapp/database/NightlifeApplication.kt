package com.yourapp.database

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.net.PlacesClient
import com.yourapp.repository.*

class NightlifeApplication : Application() {

    private val googleMapsApiKey = "AIzaSyBAq-8PYW4SqEcwHuMSUOphyHGuh2PJWaI"

    val database: AppDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "nightlife_db"
        ).fallbackToDestructiveMigration()
            .build()
    }

    private val placesClient: PlacesClient by lazy {
        Places.createClient(this)
    }

    override fun onCreate() {
        super.onCreate()
        
        // Initialize Google Places SDK
        if (!Places.isInitialized()) {
            Places.initialize(applicationContext, googleMapsApiKey)
        }

        val dbPath = applicationContext.getDatabasePath("nightlife_db").absolutePath
        Log.i("NightlifeApp", "Database file: $dbPath")
    }

    val userRepository by lazy { UserRepository(database.userDao()) }
    val venueRepository by lazy { 
        VenueRepository(database.venueDao(), placesClient) 
    }

    val friendshipRepository by lazy { FriendshipRepository(database.friendshipDao()) }
    val friendRequestRepository by lazy { FriendRequestRepository(database.friendRequestDao()) }
    val activityRepository by lazy { ActivityRepository(database.activityDao()) }
    val goingRepository by lazy { GoingRepository(database.goingDao()) }
    val eventRepository by lazy { EventRepository(database.eventDao()) }
    val ticketRepository by lazy { TicketRepository(database.ticketDao()) }
    val ticketListingRepository by lazy { TicketListingRepository(database.ticketListingDao()) }
    val transactionRepository by lazy { TransactionRepository(database.transactionDao()) }
    val chatThreadRepository by lazy { ChatThreadRepository(database.chatThreadDao()) }
    val chatParticipantRepository by lazy { ChatParticipantRepository(database.chatParticipantDao()) }
    val chatMessageRepository by lazy { ChatMessageRepository(database.chatMessageDao()) }
    val profilePostRepository by lazy { ProfilePostRepository(database.profilePostDao()) }
    val photoRepository by lazy { PhotoRepository(database.photoDao()) }
    val venuePhotoRepository by lazy { VenuePhotoRepository(database.venuePhotoDao()) }
    val achievementRepository by lazy { AchievementRepository(database.achievementDao()) }
    val userAchievementRepository by lazy { UserAchievementRepository(database.userAchievementDao()) }
    val notificationRepository by lazy { NotificationRepository(database.notificationDao()) }
    val reportRepository by lazy { ReportRepository(database.reportDao()) }
}
