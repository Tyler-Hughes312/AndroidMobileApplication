package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Going

@Dao
interface GoingDao {
    @Query("SELECT * FROM going WHERE id = :id")
    suspend fun getById(id: Long): Going?

    @Query("SELECT * FROM going")
    suspend fun getAll(): List<Going>

    @Query("SELECT * FROM going WHERE userId = :userId")
    suspend fun getByUserId(userId: String): List<Going>

    @Query("SELECT * FROM going WHERE venueId = :venueId")
    suspend fun getByVenueId(venueId: String): List<Going>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(going: Going)

    @Update
    suspend fun update(going: Going)

    @Delete
    suspend fun delete(going: Going)
}
