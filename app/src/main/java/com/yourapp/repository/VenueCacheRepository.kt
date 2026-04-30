package com.yourapp.repository

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.yourapp.model.FirestoreVenue
import com.yourapp.model.Venue
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

class VenueCacheRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance()
) {
    companion object {
        private const val TAG = "VenueCacheRepo"
        private const val REFRESH_COOLDOWN_MS = 5 * 60 * 1000L
    }
    private val refreshStateLock = Any()
    private val lastRefreshAttemptMs = mutableMapOf<String, Long>()
    private val refreshInFlight = mutableSetOf<String>()

    suspend fun getVenuesForViewport(
        centerLat: Double,
        centerLng: Double,
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double,
        minResultThreshold: Int = 12
    ): List<Venue> {
        val cityId = buildCityId(centerLat, centerLng)
        val viewportKey = buildViewportKey(centerLat, centerLng)
        val viewportRadiusMeters = estimateViewportRadiusMeters(minLat, maxLat, minLng, maxLng, centerLat)
        Log.d(
            TAG,
            "load cityId=$cityId viewportKey=$viewportKey center=($centerLat,$centerLng) bounds=[$minLat,$maxLat,$minLng,$maxLng] radiusM=$viewportRadiusMeters"
        )
        val cityDoc = firestore.collection("city_cache").document(cityId).get().await()
        val now = System.currentTimeMillis()
        val monthMs = 30L * 24L * 60L * 60L * 1000L
        val lastRefreshedAt = cityDoc.getLong("lastRefreshedAt") ?: 0L
        val isStale = (now - lastRefreshedAt) > monthMs
        val cityVenueCount = (cityDoc.getLong("venueCount") ?: -1L).toInt()

        var venues = queryBounds(cityId, minLat, maxLat, minLng, maxLng)
        Log.d(
            TAG,
            "preRefresh cityId=$cityId venues=${venues.size} cityVenueCount=$cityVenueCount cityDocExists=${cityDoc.exists()} stale=$isStale"
        )
        val shouldRefreshForLowResults = venues.isEmpty() && cityVenueCount in 0 until minResultThreshold
        val needsRefresh = !cityDoc.exists() || isStale || shouldRefreshForLowResults

        if (needsRefresh) {
            val refreshStarted = beginRefreshAttempt(cityId, viewportKey, now)
            if (refreshStarted) {
                runCatching {
                    functions
                        .getHttpsCallable("refreshCityViewport")
                        .call(
                            mapOf(
                                "cityId" to cityId,
                                "centerLat" to centerLat,
                                "centerLng" to centerLng,
                                "minLat" to minLat,
                                "maxLat" to maxLat,
                                "minLng" to minLng,
                                "maxLng" to maxLng,
                                "radiusMeters" to viewportRadiusMeters,
                                "viewportKey" to viewportKey
                            )
                        )
                        .await()
                    Log.d(TAG, "refreshCityViewport success cityId=$cityId viewportKey=$viewportKey radiusM=$viewportRadiusMeters")
                }.onFailure { refreshError ->
                    Log.e(
                        TAG,
                        "refreshCityViewport failed (venues stay empty until this succeeds). " +
                            "Check: user signed in, Functions secret GOOGLE_PLACES_API_KEY, Places API (New) enabled on that key, redeploy functions.",
                        refreshError
                    )
                }
                endRefreshAttempt(cityId, viewportKey)
            } else {
                Log.d(TAG, "skipping refresh cityId=$cityId viewportKey=$viewportKey because cooldown/in-flight guard is active")
            }
            venues = queryBounds(cityId, minLat, maxLat, minLng, maxLng)
            Log.d(TAG, "postRefresh cityId=$cityId venues=${venues.size}")
        }

        return venues.map { it.toVenue() }
    }

    suspend fun syncToRoom(venues: List<Venue>, venueRepository: VenueRepository?) {
        if (venueRepository == null || venues.isEmpty()) return
        venues.forEach { venue ->
            runCatching { venueRepository.add(venue) }
        }
    }

    private suspend fun queryBounds(
        cityId: String,
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double
    ): List<FirestoreVenue> {
        val venueQuerySnapshot = firestore.collection("city_cache")
            .document(cityId)
            .collection("venues")
            .whereEqualTo("isNightlife", true)
            .whereGreaterThanOrEqualTo("latitude", minLat)
            .whereLessThanOrEqualTo("latitude", maxLat)
            .get()
            .await()

        return venueQuerySnapshot.documents.mapNotNull { venueDocument ->
            val longitude = venueDocument.getDouble("longitude") ?: return@mapNotNull null
            if (longitude < minLng || longitude > maxLng) return@mapNotNull null
            FirestoreVenue(
                id = venueDocument.id,
                cityId = cityId,
                cityName = venueDocument.getString("cityName") ?: "",
                name = venueDocument.getString("name") ?: "Unknown",
                latitude = venueDocument.getDouble("latitude") ?: return@mapNotNull null,
                longitude = longitude,
                address = venueDocument.getString("address"),
                rating = venueDocument.getDouble("rating"),
                userRatingCount = (venueDocument.getLong("userRatingCount") ?: 0L).toInt(),
                primaryType = venueDocument.getString("primaryType"),
                types = (venueDocument.get("types") as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
                updatedAt = venueDocument.getLong("updatedAt") ?: 0L,
                isNightlife = venueDocument.getBoolean("isNightlife") ?: false
            )
        }
    }

    private fun buildCityId(lat: Double, lng: Double): String {
        val roundedLat = (lat * 10.0).toInt()
        val roundedLng = (lng * 10.0).toInt()
        return "cell_${abs(roundedLat)}_${abs(roundedLng)}_${if (lat < 0) "s" else "n"}_${if (lng < 0) "w" else "e"}"
    }

    private fun buildViewportKey(lat: Double, lng: Double): String {
        val roundedLat = (lat * 100.0).toInt()
        val roundedLng = (lng * 100.0).toInt()
        return "vp_${abs(roundedLat)}_${abs(roundedLng)}_${if (lat < 0) "s" else "n"}_${if (lng < 0) "w" else "e"}"
    }

    private fun estimateViewportRadiusMeters(
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double,
        centerLat: Double
    ): Int {
        val latMetersPerDeg = 111_320.0
        val lngMetersPerDeg = latMetersPerDeg * kotlin.math.cos(Math.toRadians(centerLat)).coerceAtLeast(0.2)
        val latSpanMeters = (maxLat - minLat).coerceAtLeast(0.0) * latMetersPerDeg
        val lngSpanMeters = (maxLng - minLng).coerceAtLeast(0.0) * lngMetersPerDeg
        val diagonal = kotlin.math.sqrt(latSpanMeters * latSpanMeters + lngSpanMeters * lngSpanMeters)
        val halfDiagonal = (diagonal / 2.0).toInt()
        return halfDiagonal.coerceIn(2_000, 30_000)
    }

    private fun beginRefreshAttempt(cityId: String, viewportKey: String, nowMs: Long): Boolean {
        val refreshKey = "$cityId:$viewportKey"
        synchronized(refreshStateLock) {
            if (refreshInFlight.contains(refreshKey)) return false
            val lastAttempt = lastRefreshAttemptMs[refreshKey] ?: 0L
            if (nowMs - lastAttempt < REFRESH_COOLDOWN_MS) return false
            refreshInFlight.add(refreshKey)
            lastRefreshAttemptMs[refreshKey] = nowMs
            return true
        }
    }

    private fun endRefreshAttempt(cityId: String, viewportKey: String) {
        val refreshKey = "$cityId:$viewportKey"
        synchronized(refreshStateLock) {
            refreshInFlight.remove(refreshKey)
        }
    }
}
