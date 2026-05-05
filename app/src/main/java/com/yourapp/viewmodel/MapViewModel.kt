package com.yourapp.viewmodel

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.places.api.model.AutocompleteSessionToken
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.FindAutocompletePredictionsRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.Venue
import com.yourapp.repository.VenueCacheRepository
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class MapViewport(
    val centerLat: Double,
    val centerLng: Double,
    val minLat: Double,
    val maxLat: Double,
    val minLng: Double,
    val maxLng: Double
)

class MapViewModel(
    private val appContext: Context,
    private val venueCacheRepository: VenueCacheRepository,
    private val fallbackVenueRepository: com.yourapp.repository.VenueRepository?,
    private val placesClient: PlacesClient?
) : ViewModel() {
    private val _venues = MutableStateFlow<List<Venue>>(emptyList())
    val venues: StateFlow<List<Venue>> = _venues.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var lastViewport: MapViewport? = null

    fun onViewportIdle(viewport: MapViewport) {
        if (!shouldReload(lastViewport, viewport)) return
        lastViewport = viewport
        viewModelScope.launch {
            _isLoading.value = true
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    venueCacheRepository.getVenuesForViewport(
                        centerLat = viewport.centerLat,
                        centerLng = viewport.centerLng,
                        minLat = viewport.minLat,
                        maxLat = viewport.maxLat,
                        minLng = viewport.minLng,
                        maxLng = viewport.maxLng
                    )
                }.getOrElse { error ->
                    Log.e(TAG, "Map venue load failed", error)
                    emptyList()
                }
            }
            Log.d(TAG, "onViewportIdle loadedVenues=${loaded.size}")
            _venues.value = loaded
            withContext(Dispatchers.IO) {
                runCatching {
                    venueCacheRepository.syncToRoom(loaded, fallbackVenueRepository)
                }.onFailure { error ->
                    Log.w(TAG, "Room sync for map venues failed", error)
                }
            }
            _isLoading.value = false
        }
    }

    /**
     * Resolves a free-text place query to coordinates and a suggested zoom for city-level framing.
     */
    suspend fun resolveSearchToLatLng(query: String): Result<Pair<LatLng, Float>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("empty query"))
        return withContext(Dispatchers.IO) {
            geocodeWithAndroid(trimmed)?.let { addr ->
                val lat = addr.latitude
                val lng = addr.longitude
                if (lat.isFinite() && lng.isFinite()) {
                    return@withContext Result.success(LatLng(lat, lng) to suggestZoomForAddress(addr))
                }
            }
            placesAutocompleteFallback(trimmed)?.let { pair ->
                return@withContext Result.success(pair)
            }
            Result.failure(NoSuchElementException("no results"))
        }
    }

    private fun suggestZoomForAddress(address: Address): Float {
        val hasLocality = !address.locality.isNullOrBlank()
        val hasAdmin = !address.adminArea.isNullOrBlank()
        return when {
            address.featureName != null && address.maxAddressLineIndex >= 0 &&
                address.locality.isNullOrBlank() -> 17f
            hasLocality && hasAdmin -> 15f
            hasAdmin -> 14f
            else -> 15f
        }
    }

    private suspend fun geocodeWithAndroid(query: String): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.getDefault())
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocationName(
                    query,
                    5,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (cont.isActive) cont.resume(addresses.toList())
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    }
                )
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocationName(query, 5) ?: emptyList()
        }
        return addresses.firstOrNull()
    }

    private suspend fun placesAutocompleteFallback(query: String): Pair<LatLng, Float>? {
        val client = placesClient ?: return null
        return runCatching {
            val token = AutocompleteSessionToken.newInstance()
            val predictionsRequest = FindAutocompletePredictionsRequest.builder()
                .setSessionToken(token)
                .setQuery(query)
                .build()
            val predictions = client.findAutocompletePredictions(predictionsRequest).await()
            val placeId = predictions.autocompletePredictions.firstOrNull()?.placeId ?: return null
            val fetchRequest = FetchPlaceRequest.newInstance(
                placeId,
                listOf(Place.Field.LOCATION, Place.Field.TYPES)
            )
            val place = client.fetchPlace(fetchRequest).await().place
            val latLng = place.location ?: return null
            val types = place.placeTypes ?: emptyList()
            val zoom = if (types.any { it.equals("locality", ignoreCase = true) }) 15f else 16f
            latLng to zoom
        }.getOrElse {
            Log.w(TAG, "Places autocomplete fallback failed", it)
            null
        }
    }

    companion object {
        private const val TAG = "MapViewModel"

        /**
         * Reload when the new viewport is not fully contained in the previous one (with padding),
         * so small pans and zoom-in reuse cached results; panning out or zooming out fetches again.
         */
        fun shouldReload(previous: MapViewport?, next: MapViewport): Boolean {
            if (previous == null) return true
            val latSpan = (previous.maxLat - previous.minLat).coerceAtLeast(1e-9)
            val lngSpan = (previous.maxLng - previous.minLng).coerceAtLeast(1e-9)
            val latPad = latSpan * 0.10
            val lngPad = lngSpan * 0.10
            val eMinLat = previous.minLat - latPad
            val eMaxLat = previous.maxLat + latPad
            val eMinLng = previous.minLng - lngPad
            val eMaxLng = previous.maxLng + lngPad
            val tol = 1e-9
            val contained = next.minLat >= eMinLat - tol &&
                next.maxLat <= eMaxLat + tol &&
                next.minLng >= eMinLng - tol &&
                next.maxLng <= eMaxLng + tol
            return !contained
        }
    }
}

class MapViewModelFactory(private val application: android.app.Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val nightlifeApplication = application as? NightlifeApplication
            ?: throw IllegalArgumentException("Application must be NightlifeApplication")
        return MapViewModel(
            appContext = application.applicationContext,
            venueCacheRepository = nightlifeApplication.venueCacheRepository,
            fallbackVenueRepository = nightlifeApplication.venueRepository,
            placesClient = nightlifeApplication.placesClientOrNull()
        ) as T
    }
}
