package com.yourapp.repository

import com.yourapp.dao.PhotoDao
import com.yourapp.model.Photo

class PhotoRepository(private val photoDao: PhotoDao) {
    suspend fun getById(id: Long): Photo? = photoDao.getById(id)
    suspend fun getAll(): List<Photo> = photoDao.getAll()
    suspend fun getByUserId(userId: String): List<Photo> = photoDao.getByUserId(userId)
    suspend fun getByProfilePostId(profilePostId: Long): List<Photo> = photoDao.getByProfilePostId(profilePostId)
    suspend fun add(photo: Photo) { photoDao.insert(photo) }
    suspend fun update(photo: Photo) { photoDao.update(photo) }
    suspend fun delete(photo: Photo) { photoDao.delete(photo) }
}
