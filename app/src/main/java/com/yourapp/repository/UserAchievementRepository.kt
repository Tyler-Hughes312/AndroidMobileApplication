package com.yourapp.repository

import com.yourapp.dao.UserAchievementDao
import com.yourapp.model.UserAchievement

class UserAchievementRepository(private val userAchievementDao: UserAchievementDao) {
    suspend fun getById(id: Long): UserAchievement? = userAchievementDao.getById(id)
    suspend fun getAll(): List<UserAchievement> = userAchievementDao.getAll()
    suspend fun getByUserId(userId: String): List<UserAchievement> = userAchievementDao.getByUserId(userId)
    suspend fun add(userAchievement: UserAchievement) { userAchievementDao.insert(userAchievement) }
    suspend fun update(userAchievement: UserAchievement) { userAchievementDao.update(userAchievement) }
    suspend fun delete(userAchievement: UserAchievement) { userAchievementDao.delete(userAchievement) }
}
