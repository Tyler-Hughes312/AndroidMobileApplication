package com.yourapp.repository

import com.yourapp.dao.AchievementDao
import com.yourapp.model.Achievement

class AchievementRepository(private val achievementDao: AchievementDao) {
    suspend fun getById(id: String): Achievement? = achievementDao.getById(id)
    suspend fun getAll(): List<Achievement> = achievementDao.getAll()
    suspend fun add(achievement: Achievement) { achievementDao.insert(achievement) }
    suspend fun update(achievement: Achievement) { achievementDao.update(achievement) }
    suspend fun delete(achievement: Achievement) { achievementDao.delete(achievement) }
}
