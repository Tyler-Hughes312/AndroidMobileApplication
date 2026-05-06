package com.yourapp.repository

import android.util.Log
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.google.android.libraries.places.api.net.SearchByTextRequest
import com.yourapp.dao.VenueDao
import com.yourapp.model.Venue
import com.yourapp.VenueDefaults
import kotlinx.coroutines.tasks.await
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

class VenueRepository(
    private val venueDao: VenueDao,
    private val placesClient: PlacesClient?
) {
    suspend fun getById(id: String): Venue? {
        val cachedVenue = venueDao.getById(id)
        if (cachedVenue != null) return cachedVenue
        val client = placesClient ?: return null
        val fetched = runCatching {
            val placeFields = listOf(
                Place.Field.ID,
                Place.Field.DISPLAY_NAME,
                Place.Field.LOCATION,
                Place.Field.FORMATTED_ADDRESS,
                Place.Field.RATING,
                Place.Field.USER_RATING_COUNT,
                Place.Field.TYPES
            )
            val request = FetchPlaceRequest.builder(id, placeFields).build()
            val place = client.fetchPlace(request).await().place
            val placeId = place.id ?: return@runCatching null
            val latLng: LatLng = place.location ?: return@runCatching null
            Venue(
                id = placeId,
                name = place.displayName ?: VenueDefaults.UNKNOWN_NAME,
                latitude = latLng.latitude,
                longitude = latLng.longitude,
                address = place.formattedAddress,
                rating = place.rating,
                userRatingCount = place.userRatingCount,
                type = if (place.placeTypes?.contains("night_club") == true) "Club" else "Bar",
                types = place.placeTypes?.joinToString(","),
                lastUpdated = System.currentTimeMillis()
            )
        }.onFailure {
            Log.w("VenueRepo", "Fetch by id failed id=$id", it)
        }.getOrNull()
        if (fetched != null) {
            runCatching { venueDao.insert(fetched) }
        }
        return fetched
    }
    suspend fun getAll(): List<Venue> = venueDao.getAll()
    suspend fun add(venue: Venue) { venueDao.insert(venue) }
    suspend fun update(venue: Venue) { venueDao.update(venue) }
    suspend fun delete(venue: Venue) { venueDao.delete(venue) }
    suspend fun deleteAll() { venueDao.deleteAll() }

    /**
     * Returns venues within a radius (in km) of the given location.
     * Implements the caching logic: checks local DB first, then API if needed.
     */
    suspend fun getNearbyVenues(
        latitude: Double,
        longitude: Double,
        radiusInKm: Double = 2.0,
        minCount: Int = 25
    ): List<Venue> {
        Log.d("VenueRepo", "Searching near: $latitude, $longitude with radius: $radiusInKm km")

        // 1. Check local database first using a bounding box approx
        val latDelta = radiusInKm / 111.0
        val lngDelta = radiusInKm / (111.0 * cos(Math.toRadians(latitude)))
        
        val localVenues = venueDao.getVenuesInRegion(
            minLat = latitude - latDelta,
            maxLat = latitude + latDelta,
            minLng = longitude - lngDelta,
            maxLng = longitude + lngDelta
        )

        // Filter by actual distance and check freshness (e.g., 24 hours)
        val now = System.currentTimeMillis()
        val oneDay = 24 * 60 * 60 * 1000L
        val freshVenues = localVenues.filter { 
            calculateDistance(latitude, longitude, it.latitude, it.longitude) <= radiusInKm &&
            (now - it.lastUpdated) < oneDay
        }

        Log.d("VenueRepo", "Found ${freshVenues.size} fresh venues locally")

        // 2. If enough fresh venues found, return them
        if (freshVenues.size >= minCount) {
            return freshVenues
                .sortedByDescending { popularityScore(it, latitude, longitude, radiusInKm) }
        }

        // 3. Otherwise, fetch from Google Places API
        if (placesClient == null) {
            Log.w("VenueRepo", "PlacesClient not initialized - returning local results")
            return freshVenues 
        }

        try {
            Log.d("VenueRepo", "Fetching from Google Places API...")
            val placeFields = listOf(
                Place.Field.ID,
                Place.Field.DISPLAY_NAME,
                Place.Field.LOCATION,
                Place.Field.FORMATTED_ADDRESS,
                Place.Field.RATING,
                Place.Field.USER_RATING_COUNT,
                Place.Field.TYPES
            )
            val queryTerms = listOf(
                "bars",
                "night clubs",
                "cocktail bars",
                "live music bars"
            )
            val apiVenueMap = linkedMapOf<String, Venue>()

            queryTerms.forEach { term ->
                val request = SearchByTextRequest.builder(term, placeFields)
                    .setLocationBias(com.google.android.libraries.places.api.model.RectangularBounds.newInstance(
                        com.google.android.gms.maps.model.LatLng(latitude - latDelta, longitude - lngDelta),
                        com.google.android.gms.maps.model.LatLng(latitude + latDelta, longitude + lngDelta)
                    ))
                    .setMaxResultCount(20)
                    .build()

                val response = placesClient.searchByText(request).await()
                Log.d("VenueRepo", "API returned ${response.places.size} results for term: $term")

                response.places.forEach { place ->
                    val id = place.id ?: return@forEach
                    apiVenueMap[id] = Venue(
                        id = id,
                        name = place.displayName ?: VenueDefaults.UNKNOWN_NAME,
                        latitude = place.location?.latitude ?: 0.0,
                        longitude = place.location?.longitude ?: 0.0,
                        address = place.formattedAddress,
                        rating = place.rating,
                        userRatingCount = place.userRatingCount,
                        type = if (place.placeTypes?.contains("night_club") == true) "Club" else "Bar",
                        types = place.placeTypes?.joinToString(","),
                        lastUpdated = now
                    )
                }
            }
            val apiVenues = apiVenueMap.values.toList()

            // 4. Cache new venues in local DB
            if (apiVenues.isNotEmpty()) {
                Log.d("VenueRepo", "Caching ${apiVenues.size} venues to database")
                venueDao.insertAll(apiVenues)
            }

            // Return combined/updated list
            return venueDao.getVenuesInRegion(
                latitude - latDelta, latitude + latDelta,
                longitude - lngDelta, longitude + lngDelta
            ).filter { calculateDistance(latitude, longitude, it.latitude, it.longitude) <= radiusInKm }
                .sortedByDescending { popularityScore(it, latitude, longitude, radiusInKm) }
        } catch (placesFetchError: Exception) {
            Log.e("VenueRepo", "API fetch failed", placesFetchError)
            return freshVenues
                .sortedByDescending { popularityScore(it, latitude, longitude, radiusInKm) }
        }
    }

    /**
     * Popularity ranking:
     * - strongest weight: number of ratings (social proof)
     * - secondary: average rating quality
     * - minor: proximity within the selected radius
     * - minor: nightlife type boost
     */
    private fun popularityScore(venue: Venue, originLat: Double, originLng: Double, radiusInKm: Double): Double {
        val ratingCountScore = ln((venue.userRatingCount ?: 0).toDouble() + 1.0)
        val ratingScore = venue.rating ?: 0.0
        val distanceKm = calculateDistance(originLat, originLng, venue.latitude, venue.longitude)
        val clampedDistance = distanceKm.coerceAtMost(radiusInKm)
        val proximityScore = (radiusInKm - clampedDistance) / radiusInKm
        val typeBoost = if (venue.type.equals("Club", ignoreCase = true)) 0.2 else 0.0
        return (ratingCountScore * 0.60) + (ratingScore * 0.30) + (proximityScore * 0.10) + typeBoost
    }

    private fun calculateDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val haversineCentralAngleComponent = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        val angularDistanceRadians = 2 * atan2(
            sqrt(haversineCentralAngleComponent),
            sqrt(1 - haversineCentralAngleComponent)
        )
        return earthRadiusKm * angularDistanceRadians
    }
}
