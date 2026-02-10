package com.yourapp.repository

import com.yourapp.dao.FriendshipDao
import com.yourapp.model.Friendship

class FriendshipRepository(private val friendshipDao: FriendshipDao) {
    suspend fun getById(id: Long): Friendship? = friendshipDao.getById(id)
    suspend fun getAll(): List<Friendship> = friendshipDao.getAll()
    suspend fun getByUserId(userId: String): List<Friendship> = friendshipDao.getByUserId(userId)
    suspend fun add(friendship: Friendship) { friendshipDao.insert(friendship) }
    suspend fun update(friendship: Friendship) { friendshipDao.update(friendship) }
    suspend fun delete(friendship: Friendship) { friendshipDao.delete(friendship) }
    suspend fun deleteAll() { friendshipDao.deleteAll() }
}
