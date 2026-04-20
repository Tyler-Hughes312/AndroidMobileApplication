package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Venue

@Dao
interface VenueDao {
    @Query("SELECT * FROM venues WHERE id = :id")
    suspend fun getById(id: String): Venue?

    @Query("SELECT * FROM venues")
    suspend fun getAll(): List<Venue>

    @Query("""
        SELECT * FROM venues 
        WHERE latitude BETWEEN :minLat AND :maxLat 
          AND longitude BETWEEN :minLng AND :maxLng
    """)
    suspend fun getVenuesInRegion(minLat: Double, maxLat: Double, minLng: Double, maxLng: Double): List<Venue>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(venue: Venue)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(venues: List<Venue>)

    @Update
    suspend fun update(venue: Venue)

    @Delete
    suspend fun delete(venue: Venue)

    @Query("DELETE FROM venues")
    suspend fun deleteAll(): Int
}
