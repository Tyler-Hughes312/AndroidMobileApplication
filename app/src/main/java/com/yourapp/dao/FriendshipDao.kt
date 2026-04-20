package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Friendship

@Dao
interface FriendshipDao {
    @Query("SELECT * FROM friendships WHERE id = :id")
    suspend fun getById(id: Long): Friendship?

    @Query("SELECT * FROM friendships")
    suspend fun getAll(): List<Friendship>

    @Query("SELECT * FROM friendships WHERE userId = :userId OR friendId = :userId")
    suspend fun getByUserId(userId: String): List<Friendship>

    /*
     * Prompt intent (Profile backend plan):
     * - getFollowersOf(userId): users who follow the given user (friendId = profile user).
     * - getFollowingBy(userId): users the given user follows (userId = profile user).
     */
    // Returns users who follow this profile (friendId matches the profile user).
    @Query("SELECT * FROM friendships WHERE friendId = :userId")
    suspend fun getFollowersOf(userId: String): List<Friendship>

    // Returns users this profile follows (userId is the profile user).
    @Query("SELECT * FROM friendships WHERE userId = :userId")
    suspend fun getFollowingBy(userId: String): List<Friendship>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(friendship: Friendship)

    @Update
    suspend fun update(friendship: Friendship)

    @Delete
    suspend fun delete(friendship: Friendship)

    @Query("DELETE FROM friendships")
    suspend fun deleteAll(): Int
}
