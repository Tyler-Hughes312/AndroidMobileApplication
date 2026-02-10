package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.VenuePhoto

@Dao
interface VenuePhotoDao {
    @Query("SELECT * FROM venue_photos WHERE id = :id")
    suspend fun getById(id: Long): VenuePhoto?

    @Query("SELECT * FROM venue_photos")
    suspend fun getAll(): List<VenuePhoto>

    @Query("SELECT * FROM venue_photos WHERE venueId = :venueId")
    suspend fun getByVenueId(venueId: String): List<VenuePhoto>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(venuePhoto: VenuePhoto)

    @Update
    suspend fun update(venuePhoto: VenuePhoto)

    @Delete
    suspend fun delete(venuePhoto: VenuePhoto)
}
