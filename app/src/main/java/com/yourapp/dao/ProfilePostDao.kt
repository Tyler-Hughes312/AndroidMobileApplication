package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.ProfilePost

@Dao
interface ProfilePostDao {
    @Query("SELECT * FROM profile_posts WHERE id = :id")
    suspend fun getById(id: Long): ProfilePost?

    @Query("SELECT * FROM profile_posts")
    suspend fun getAll(): List<ProfilePost>

    @Query("SELECT * FROM profile_posts WHERE userId = :userId ORDER BY createdAt DESC")
    suspend fun getByUserId(userId: String): List<ProfilePost>

    @Query("SELECT * FROM profile_posts WHERE taggedVenueId = :venueId ORDER BY createdAt DESC")
    suspend fun getByTaggedVenueId(venueId: String): List<ProfilePost>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profilePost: ProfilePost)

    @Update
    suspend fun update(profilePost: ProfilePost)

    @Delete
    suspend fun delete(profilePost: ProfilePost)
}
