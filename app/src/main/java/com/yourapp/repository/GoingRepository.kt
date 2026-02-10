package com.yourapp.repository

import com.yourapp.dao.GoingDao
import com.yourapp.model.Going

class GoingRepository(private val goingDao: GoingDao) {
    suspend fun getById(id: Long): Going? = goingDao.getById(id)
    suspend fun getAll(): List<Going> = goingDao.getAll()
    suspend fun getByUserId(userId: String): List<Going> = goingDao.getByUserId(userId)
    suspend fun getByVenueId(venueId: String): List<Going> = goingDao.getByVenueId(venueId)
    suspend fun add(going: Going) { goingDao.insert(going) }
    suspend fun update(going: Going) { goingDao.update(going) }
    suspend fun delete(going: Going) { goingDao.delete(going) }
}
