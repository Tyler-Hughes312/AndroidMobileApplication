package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Activity

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity WHERE id = :id")
    suspend fun getById(id: Long): Activity?

    @Query("SELECT * FROM activity ORDER BY createdAt DESC")
    suspend fun getAll(): List<Activity>

    @Query("SELECT * FROM activity WHERE authorId = :authorId ORDER BY createdAt DESC")
    suspend fun getByAuthorId(authorId: String): List<Activity>

    @Query(
        "SELECT venueName FROM activity " +
            "WHERE venueId = :venueId AND venueName IS NOT NULL AND venueName != '' " +
            "ORDER BY createdAt DESC LIMIT 1"
    )
    suspend fun getLatestVenueNameByVenueId(venueId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(activity: Activity)

    @Update
    suspend fun update(activity: Activity)

    @Delete
    suspend fun delete(activity: Activity)
}
