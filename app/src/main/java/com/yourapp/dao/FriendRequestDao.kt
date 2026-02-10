package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.FriendRequest

@Dao
interface FriendRequestDao {
    @Query("SELECT * FROM friend_requests WHERE id = :id")
    suspend fun getById(id: Long): FriendRequest?

    @Query("SELECT * FROM friend_requests")
    suspend fun getAll(): List<FriendRequest>

    @Query("SELECT * FROM friend_requests WHERE toUserId = :userId AND accepted = 0")
    suspend fun getPendingForUser(userId: String): List<FriendRequest>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(friendRequest: FriendRequest)

    @Update
    suspend fun update(friendRequest: FriendRequest)

    @Delete
    suspend fun delete(friendRequest: FriendRequest)
}
