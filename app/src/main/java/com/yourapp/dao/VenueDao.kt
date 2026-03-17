package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Venue
import kotlinx.coroutines.flow.Flow

@Dao
interface VenueDao {
    @Query("SELECT * FROM venues WHERE id = :id")
    suspend fun getById(id: String): Venue?

    @Query("SELECT * FROM venues")
    fun getAllFlow(): Flow<List<Venue>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(venues: List<Venue>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(venue: Venue)

    @Update
    suspend fun update(venue: Venue)

    @Delete
    suspend fun delete(venue: Venue)
}
