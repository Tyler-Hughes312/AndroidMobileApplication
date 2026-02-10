package com.yourapp.dao

import androidx.room.*
import com.yourapp.model.UserAchievement

@Dao
interface UserAchievementDao {
    @Query("SELECT * FROM user_achievements WHERE id = :id")
    suspend fun getById(id: Long): UserAchievement?

    @Query("SELECT * FROM user_achievements")
    suspend fun getAll(): List<UserAchievement>

    @Query("SELECT * FROM user_achievements WHERE userId = :userId")
    suspend fun getByUserId(userId: String): List<UserAchievement>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(userAchievement: UserAchievement)

    @Update
    suspend fun update(userAchievement: UserAchievement)

    @Delete
    suspend fun delete(userAchievement: UserAchievement)
}
