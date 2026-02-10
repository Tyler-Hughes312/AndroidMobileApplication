package com.yourapp.database

// Prompt: Connect to an SQLite database in this repository; create the database using the
// structure of the user database with MVVM already created. This is the Room Database
// definition (entities, version, TypeConverters) and the single source for UserDao.

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yourapp.dao.*
import com.yourapp.model.*

@Database(
    entities = [
        User::class,
        Venue::class,
        Friendship::class,
        FriendRequest::class,
        Activity::class,
        Going::class,
        Event::class,
        Ticket::class,
        TicketListing::class,
        Transaction::class,
        ChatThread::class,
        ChatParticipant::class,
        ChatMessage::class,
        ProfilePost::class,
        Photo::class,
        VenuePhoto::class,
        Achievement::class,
        UserAchievement::class,
        Notification::class,
        Report::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun venueDao(): VenueDao
    abstract fun friendshipDao(): FriendshipDao
    abstract fun friendRequestDao(): FriendRequestDao
    abstract fun activityDao(): ActivityDao
    abstract fun goingDao(): GoingDao
    abstract fun eventDao(): EventDao
    abstract fun ticketDao(): TicketDao
    abstract fun ticketListingDao(): TicketListingDao
    abstract fun transactionDao(): TransactionDao
    abstract fun chatThreadDao(): ChatThreadDao
    abstract fun chatParticipantDao(): ChatParticipantDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun profilePostDao(): ProfilePostDao
    abstract fun photoDao(): PhotoDao
    abstract fun venuePhotoDao(): VenuePhotoDao
    abstract fun achievementDao(): AchievementDao
    abstract fun userAchievementDao(): UserAchievementDao
    abstract fun notificationDao(): NotificationDao
    abstract fun reportDao(): ReportDao
}
