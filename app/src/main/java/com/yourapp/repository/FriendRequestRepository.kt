package com.yourapp.repository

import com.yourapp.dao.FriendRequestDao
import com.yourapp.model.FriendRequest

class FriendRequestRepository(private val friendRequestDao: FriendRequestDao) {
    suspend fun getById(id: Long): FriendRequest? = friendRequestDao.getById(id)
    suspend fun getAll(): List<FriendRequest> = friendRequestDao.getAll()
    suspend fun getPendingForUser(userId: String): List<FriendRequest> = friendRequestDao.getPendingForUser(userId)
    suspend fun add(friendRequest: FriendRequest) { friendRequestDao.insert(friendRequest) }
    suspend fun update(friendRequest: FriendRequest) { friendRequestDao.update(friendRequest) }
    suspend fun delete(friendRequest: FriendRequest) { friendRequestDao.delete(friendRequest) }
}
