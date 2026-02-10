package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Photo

@Dao
interface PhotoDao {
    @Query("SELECT * FROM photos WHERE id = :id")
    suspend fun getById(id: Long): Photo?

    @Query("SELECT * FROM photos")
    suspend fun getAll(): List<Photo>

    @Query("SELECT * FROM photos WHERE userId = :userId")
    suspend fun getByUserId(userId: String): List<Photo>

    @Query("SELECT * FROM photos WHERE profilePostId = :profilePostId")
    suspend fun getByProfilePostId(profilePostId: Long): List<Photo>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(photo: Photo)

    @Update
    suspend fun update(photo: Photo)

    @Delete
    suspend fun delete(photo: Photo)
}
