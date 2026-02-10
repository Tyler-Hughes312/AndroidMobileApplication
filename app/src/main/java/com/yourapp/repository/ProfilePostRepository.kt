package com.yourapp.repository

import com.yourapp.dao.ProfilePostDao
import com.yourapp.model.ProfilePost

class ProfilePostRepository(private val profilePostDao: ProfilePostDao) {
    suspend fun getById(id: Long): ProfilePost? = profilePostDao.getById(id)
    suspend fun getAll(): List<ProfilePost> = profilePostDao.getAll()
    suspend fun getByUserId(userId: String): List<ProfilePost> = profilePostDao.getByUserId(userId)
    suspend fun add(profilePost: ProfilePost) { profilePostDao.insert(profilePost) }
    suspend fun update(profilePost: ProfilePost) { profilePostDao.update(profilePost) }
    suspend fun delete(profilePost: ProfilePost) { profilePostDao.delete(profilePost) }
}
