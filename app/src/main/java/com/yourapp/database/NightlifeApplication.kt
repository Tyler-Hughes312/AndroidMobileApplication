package com.yourapp.database

// Prompt: Connect to an SQLite database in this repository; create the database using the
// structure of the user database with MVVM already created. Application subclass that
// builds the SQLite DB (nightlife_db) and exposes it and all repositories for MVVM.

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.yourapp.repository.*

class NightlifeApplication : Application() {

    val database: AppDatabase by lazy {
        Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "nightlife_db"
        ).fallbackToDestructiveMigration()
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        val dbPath = applicationContext.getDatabasePath("nightlife_db").absolutePath
        Log.i("NightlifeApp", "Database file: $dbPath")
    }

    val userRepository: UserRepository by lazy { UserRepository(database.userDao()) }
    val venueRepository: VenueRepository by lazy { VenueRepository(database.venueDao()) }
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
    val profilePostRepository: ProfilePostRepository by lazy { ProfilePostRepository(database.profilePostDao()) }
    val photoRepository: PhotoRepository by lazy { PhotoRepository(database.photoDao()) }
    val venuePhotoRepository: VenuePhotoRepository by lazy { VenuePhotoRepository(database.venuePhotoDao()) }
    val achievementRepository: AchievementRepository by lazy { AchievementRepository(database.achievementDao()) }
    val userAchievementRepository: UserAchievementRepository by lazy { UserAchievementRepository(database.userAchievementDao()) }
    val notificationRepository: NotificationRepository by lazy { NotificationRepository(database.notificationDao()) }
    val reportRepository: ReportRepository by lazy { ReportRepository(database.reportDao()) }
}
