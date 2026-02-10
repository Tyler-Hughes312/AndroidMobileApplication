package com.yourapp.repository

import com.yourapp.dao.VenueDao
import com.yourapp.model.Venue

class VenueRepository(private val venueDao: VenueDao) {
    suspend fun getById(id: String): Venue? = venueDao.getById(id)
    suspend fun getAll(): List<Venue> = venueDao.getAll()
    suspend fun add(venue: Venue) { venueDao.insert(venue) }
    suspend fun update(venue: Venue) { venueDao.update(venue) }
    suspend fun delete(venue: Venue) { venueDao.delete(venue) }
    suspend fun deleteAll() { venueDao.deleteAll() }
}
