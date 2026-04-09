package com.yourapp.repository

// -------- AI usage (prompts) --------
// Prompt: "Implement Firebase-Primary Data Migration Plan" for venues:
//         Firestore is source-of-truth; Room is synchronized cache with offline fallback.

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.yourapp.dao.VenueDao
import com.yourapp.model.Venue

class VenueRepository(private val venueDao: VenueDao) {
    private val firestore by lazy { FirebaseFirestore.getInstance() }

    suspend fun getById(id: String): Venue? {
        val remote = runCatching {
            Tasks.await(
                firestore.collection("venues")
                    .document(id)
                    .get(Source.SERVER)
            )
        }.getOrNull()
        val mappedRemote = remote?.takeIf { it.exists() }?.let { doc ->
            Venue(
                id = doc.id,
                name = doc.getString("name") ?: return@let null,
                latitude = doc.getDouble("latitude") ?: 0.0,
                longitude = doc.getDouble("longitude") ?: 0.0,
                address = doc.getString("address"),
                fetchedAtLat = doc.getDouble("fetchedAtLat"),
                fetchedAtLng = doc.getDouble("fetchedAtLng")
            )
        }
        if (mappedRemote != null) {
            venueDao.insert(mappedRemote)
            return mappedRemote
        }
        return venueDao.getById(id)
    }

    suspend fun getAll(): List<Venue> {
        val remote = syncFromFirebase()
        return if (remote.isNotEmpty()) remote else venueDao.getAll()
    }

    suspend fun add(venue: Venue) {
        runCatching {
            Tasks.await(
                firestore.collection("venues")
                    .document(venue.id)
                    .set(
                        mapOf(
                            "name" to venue.name,
                            "latitude" to venue.latitude,
                            "longitude" to venue.longitude,
                            "address" to venue.address,
                            "fetchedAtLat" to venue.fetchedAtLat,
                            "fetchedAtLng" to venue.fetchedAtLng
                        )
                    )
            )
        }
        venueDao.insert(venue)
    }

    suspend fun update(venue: Venue) {
        add(venue)
    }

    suspend fun delete(venue: Venue) {
        runCatching {
            Tasks.await(
                firestore.collection("venues")
                    .document(venue.id)
                    .delete()
            )
        }
        venueDao.delete(venue)
    }

    suspend fun deleteAll() {
        runCatching {
            val docs = Tasks.await(firestore.collection("venues").get())
            docs.documents.forEach { doc ->
                Tasks.await(doc.reference.delete())
            }
        }
        venueDao.deleteAll()
    }

    suspend fun syncFromFirebase(): List<Venue> {
        val docs = runCatching {
            Tasks.await(firestore.collection("venues").get(Source.SERVER)).documents
        }.getOrDefault(emptyList())
        val mapped = docs.mapNotNull { doc ->
            val name = doc.getString("name") ?: return@mapNotNull null
            Venue(
                id = doc.id,
                name = name,
                latitude = doc.getDouble("latitude") ?: 0.0,
                longitude = doc.getDouble("longitude") ?: 0.0,
                address = doc.getString("address"),
                fetchedAtLat = doc.getDouble("fetchedAtLat"),
                fetchedAtLng = doc.getDouble("fetchedAtLng")
            )
        }
        mapped.forEach { venueDao.insert(it) }
        return mapped
    suspend fun getById(id: String): Venue? = venueDao.getById(id)
    suspend fun getAll(): List<Venue> = venueDao.getAll()
    suspend fun add(venue: Venue) { venueDao.insert(venue) }
    suspend fun update(venue: Venue) { venueDao.update(venue) }
    suspend fun delete(venue: Venue) { venueDao.delete(venue) }
    suspend fun deleteAll() { venueDao.deleteAll() }

    /**
     * Fetches venues near the specified location.
     * Currently a placeholder to resolve build errors.
     */
    suspend fun fetchNearbyVenues(latitude: Double, longitude: Double) {
        // Implementation for fetching nearby venues from a remote API or local database
    }
}
