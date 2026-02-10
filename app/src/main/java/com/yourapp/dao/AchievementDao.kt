package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.Achievement

@Dao
interface AchievementDao {
    @Query("SELECT * FROM achievements WHERE id = :id")
    suspend fun getById(id: String): Achievement?

    @Query("SELECT * FROM achievements")
    suspend fun getAll(): List<Achievement>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(achievement: Achievement)

    @Update
    suspend fun update(achievement: Achievement)

    @Delete
    suspend fun delete(achievement: Achievement)
}
