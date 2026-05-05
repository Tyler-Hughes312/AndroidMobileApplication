package com.yourapp.repository

import com.yourapp.dao.ActivityDao
import com.yourapp.model.Activity

class ActivityRepository(private val activityDao: ActivityDao) {
    suspend fun getById(id: Long): Activity? = activityDao.getById(id)
    suspend fun getAll(): List<Activity> = activityDao.getAll()
    suspend fun getByAuthorId(authorId: String): List<Activity> = activityDao.getByAuthorId(authorId)
    suspend fun getLatestVenueNameByVenueId(venueId: String): String? = activityDao.getLatestVenueNameByVenueId(venueId)
    suspend fun add(activity: Activity) { activityDao.insert(activity) }
    suspend fun update(activity: Activity) { activityDao.update(activity) }
    suspend fun delete(activity: Activity) { activityDao.delete(activity) }
}
