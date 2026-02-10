package com.yourapp.repository

import com.yourapp.dao.NotificationDao
import com.yourapp.model.Notification

class NotificationRepository(private val notificationDao: NotificationDao) {
    suspend fun getById(id: Long): Notification? = notificationDao.getById(id)
    suspend fun getAll(): List<Notification> = notificationDao.getAll()
    suspend fun getByUserId(userId: String): List<Notification> = notificationDao.getByUserId(userId)
    suspend fun add(notification: Notification) { notificationDao.insert(notification) }
    suspend fun update(notification: Notification) { notificationDao.update(notification) }
    suspend fun delete(notification: Notification) { notificationDao.delete(notification) }
}
