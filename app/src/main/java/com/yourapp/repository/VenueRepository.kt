package com.yourapp.repository

import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.model.CircularBounds
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.api.net.SearchNearbyRequest
import com.yourapp.dao.VenueDao
import com.yourapp.model.Venue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

class VenueRepository(
    private val venueDao: VenueDao,
    private val placesClient: PlacesClient
) {
    // Expose a Flow of venues. The UI will observe this and update automatically
    // whenever the database changes.
    val allVenues: Flow<List<Venue>> = venueDao.getAllFlow()

    /**
     * Fetches venues from Google Places API and saves them to the local database.
     */
    suspend fun fetchNearbyVenues(latitude: Double, longitude: Double) {
        try {
            val center = LatLng(latitude, longitude)
            
            // Define the fields to return (using New Places SDK fields)
            val placeFields = listOf(
                Place.Field.ID,
                Place.Field.DISPLAY_NAME,
                Place.Field.LOCATION,
                Place.Field.FORMATTED_ADDRESS
            )

            // Create the request for nearby bars and nightclubs
            val request = SearchNearbyRequest.builder(
                CircularBounds.newInstance(center, 5000.0), // 5km radius
                placeFields
            )
            // Broaden types to capture more nightlife spots
            .setIncludedTypes(listOf(
                "bar", 
                "night_club", 
                "cocktail_bar", 
                "brewery", 
                "wine_bar", 
                "jazz_club", 
                "karaoke"
            ))
            .setMaxResultCount(20) // Max allowed for New Nearby Search is 20
            .setRankPreference(SearchNearbyRequest.RankPreference.POPULARITY)
            .build()

            // Fetch results and await completion
            val response = placesClient.searchNearby(request).await()
            
            // Map Google Places to our local Room Venue entities
            val venues = response.places.map { place ->
                Venue(
                    id = place.id ?: "",
                    name = place.displayName ?: "Unknown Venue",
                    latitude = place.location?.latitude ?: latitude,
                    longitude = place.location?.longitude ?: longitude,
                    address = place.formattedAddress ?: "",
                    fetchedAtLat = latitude,
                    fetchedAtLng = longitude
                )
            }
            
            // Update the local database
            venueDao.insertAll(venues)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun getById(id: String): Venue? = venueDao.getById(id)
    suspend fun add(venue: Venue) { venueDao.insert(venue) }
    suspend fun update(venue: Venue) { venueDao.update(venue) }
    suspend fun delete(venue: Venue) { venueDao.delete(venue) }
}
