package com.yourapp.repository

import android.util.Log
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.yourapp.FirebaseFunctionPayloadFields
import com.yourapp.FirebaseFunctionsNames
import com.yourapp.FirestoreCollections
import com.yourapp.FirestoreFields
import com.yourapp.VenueDefaults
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
    private val viewportCacheLock = Any()
    private val viewportVenueCache = mutableMapOf<String, List<Venue>>()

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
        val cacheKey = "$cityId:$viewportKey"
        val viewportRadiusMeters = estimateViewportRadiusMeters(minLat, maxLat, minLng, maxLng, centerLat)
        val cachedVenues = synchronized(viewportCacheLock) { viewportVenueCache[cacheKey] }
        if (cachedVenues != null) {
            Log.d(TAG, "cacheHit cityId=$cityId viewportKey=$viewportKey venues=${cachedVenues.size}")
            return cachedVenues
        }
        Log.d(
            TAG,
            "load cityId=$cityId viewportKey=$viewportKey center=($centerLat,$centerLng) bounds=[$minLat,$maxLat,$minLng,$maxLng] radiusM=$viewportRadiusMeters"
        )
        val cityDoc = firestore.collection(FirestoreCollections.CITY_CACHE).document(cityId).get().await()
        val now = System.currentTimeMillis()
        val monthMs = 30L * 24L * 60L * 60L * 1000L
        val lastRefreshedAt = cityDoc.getLong(FirestoreFields.LAST_REFRESHED_AT) ?: 0L
        val isStale = (now - lastRefreshedAt) > monthMs
        val cityVenueCount = (cityDoc.getLong(FirestoreFields.VENUE_COUNT) ?: -1L).toInt()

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
                        .getHttpsCallable(FirebaseFunctionsNames.REFRESH_CITY_VIEWPORT)
                        .call(
                            mapOf(
                                FirebaseFunctionPayloadFields.CITY_ID to cityId,
                                FirebaseFunctionPayloadFields.CENTER_LATITUDE to centerLat,
                                FirebaseFunctionPayloadFields.CENTER_LONGITUDE to centerLng,
                                FirebaseFunctionPayloadFields.MIN_LATITUDE to minLat,
                                FirebaseFunctionPayloadFields.MAX_LATITUDE to maxLat,
                                FirebaseFunctionPayloadFields.MIN_LONGITUDE to minLng,
                                FirebaseFunctionPayloadFields.MAX_LONGITUDE to maxLng,
                                FirebaseFunctionPayloadFields.RADIUS_METERS to viewportRadiusMeters,
                                FirebaseFunctionPayloadFields.VIEWPORT_KEY to viewportKey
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

        val mappedVenues = venues.map { it.toVenue() }
        synchronized(viewportCacheLock) {
            viewportVenueCache[cacheKey] = mappedVenues
        }
        return mappedVenues
    }

    suspend fun syncToRoom(venues: List<Venue>, venueRepository: VenueRepository?) {
        if (venueRepository == null || venues.isEmpty()) return
        venues.forEach { venue ->
            runCatching { venueRepository.add(venue) }
        }
    }

    suspend fun getVenueById(venueId: String): Venue? {
        if (venueId.isBlank()) return null
        val venueDocument = runCatching {
            firestore.collectionGroup(FirestoreCollections.VENUES)
                .whereEqualTo(FieldPath.documentId(), venueId)
                .limit(1)
                .get()
                .await()
                .documents
                .firstOrNull()
        }.getOrNull() ?: return null
        val cityId = venueDocument.reference.parent.parent?.id ?: return null
        val longitude = venueDocument.getDouble(FirestoreFields.LONGITUDE) ?: return null
        return FirestoreVenue(
            id = venueDocument.id,
            cityId = cityId,
            cityName = venueDocument.getString(FirestoreFields.CITY_NAME) ?: "",
            name = venueDocument.getString(FirestoreFields.NAME) ?: VenueDefaults.UNKNOWN_NAME,
            latitude = venueDocument.getDouble(FirestoreFields.LATITUDE) ?: return null,
            longitude = longitude,
            address = venueDocument.getString(FirestoreFields.ADDRESS),
            rating = venueDocument.getDouble(FirestoreFields.RATING),
            userRatingCount = (venueDocument.getLong(FirestoreFields.USER_RATING_COUNT) ?: 0L).toInt(),
            primaryType = venueDocument.getString(FirestoreFields.PRIMARY_TYPE),
            types = (venueDocument.get(FirestoreFields.TYPES) as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
            updatedAt = venueDocument.getLong(FirestoreFields.UPDATED_AT) ?: 0L,
            isNightlife = venueDocument.getBoolean(FirestoreFields.IS_NIGHTLIFE) ?: false
        ).toVenue()
    }

    private suspend fun queryBounds(
        cityId: String,
        minLat: Double,
        maxLat: Double,
        minLng: Double,
        maxLng: Double
    ): List<FirestoreVenue> {
        val venueQuerySnapshot = firestore.collection(FirestoreCollections.CITY_CACHE)
            .document(cityId)
            .collection(FirestoreCollections.VENUES)
            .whereEqualTo(FirestoreFields.IS_NIGHTLIFE, true)
            .whereGreaterThanOrEqualTo(FirestoreFields.LATITUDE, minLat)
            .whereLessThanOrEqualTo(FirestoreFields.LATITUDE, maxLat)
            .get()
            .await()

        return venueQuerySnapshot.documents.mapNotNull { venueDocument ->
            val longitude = venueDocument.getDouble(FirestoreFields.LONGITUDE) ?: return@mapNotNull null
            if (longitude < minLng || longitude > maxLng) return@mapNotNull null
            FirestoreVenue(
                id = venueDocument.id,
                cityId = cityId,
                cityName = venueDocument.getString(FirestoreFields.CITY_NAME) ?: "",
                name = venueDocument.getString(FirestoreFields.NAME) ?: VenueDefaults.UNKNOWN_NAME,
                latitude = venueDocument.getDouble(FirestoreFields.LATITUDE) ?: return@mapNotNull null,
                longitude = longitude,
                address = venueDocument.getString(FirestoreFields.ADDRESS),
                rating = venueDocument.getDouble(FirestoreFields.RATING),
                userRatingCount = (venueDocument.getLong(FirestoreFields.USER_RATING_COUNT) ?: 0L).toInt(),
                primaryType = venueDocument.getString(FirestoreFields.PRIMARY_TYPE),
                types = (venueDocument.get(FirestoreFields.TYPES) as? List<*>)?.mapNotNull { it?.toString() } ?: emptyList(),
                updatedAt = venueDocument.getLong(FirestoreFields.UPDATED_AT) ?: 0L,
                isNightlife = venueDocument.getBoolean(FirestoreFields.IS_NIGHTLIFE) ?: false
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
