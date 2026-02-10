package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Notification

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications WHERE id = :id")
    suspend fun getById(id: Long): Notification?

    @Query("SELECT * FROM notifications")
    suspend fun getAll(): List<Notification>

    @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY createdAt DESC")
    suspend fun getByUserId(userId: String): List<Notification>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: Notification)

    @Update
    suspend fun update(notification: Notification)

    @Delete
    suspend fun delete(notification: Notification)
}
