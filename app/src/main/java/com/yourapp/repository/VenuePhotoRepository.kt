package com.yourapp.repository

import com.yourapp.dao.VenuePhotoDao
import com.yourapp.model.VenuePhoto

class VenuePhotoRepository(private val venuePhotoDao: VenuePhotoDao) {
    suspend fun getById(id: Long): VenuePhoto? = venuePhotoDao.getById(id)
    suspend fun getAll(): List<VenuePhoto> = venuePhotoDao.getAll()
    suspend fun getByVenueId(venueId: String): List<VenuePhoto> = venuePhotoDao.getByVenueId(venueId)
    suspend fun add(venuePhoto: VenuePhoto) { venuePhotoDao.insert(venuePhoto) }
    suspend fun update(venuePhoto: VenuePhoto) { venuePhotoDao.update(venuePhoto) }
    suspend fun delete(venuePhoto: VenuePhoto) { venuePhotoDao.delete(venuePhoto) }
}
