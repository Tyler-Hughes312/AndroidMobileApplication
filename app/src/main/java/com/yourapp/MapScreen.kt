package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         â†’ Moved map labels/actions into string resources and reused shared map/location constants instead of inline fallback values.

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import com.yourapp.model.Venue
import com.yourapp.viewmodel.MapViewport
import kotlin.math.cos
import kotlin.math.pow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.yourapp.ui.theme.NightLifeStyle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

@SuppressLint("MissingPermission")
@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun NightLifeMapScreen(
    venues: List<Venue> = emptyList(),
    onViewportChanged: (MapViewport) -> Unit = {},
    resolveMapSearch: suspend (String) -> Result<Pair<LatLng, Float>> = {
        Result.failure(IllegalStateException("resolveMapSearch not wired"))
    },
    currentPage: Int = 2,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenBarDetails: (String) -> Unit = {}
) {
    // Fallback coordinates used only when device location is unavailable.
    val defaultLocation = LatLng(DefaultMapLocation.LATITUDE, DefaultMapLocation.LONGITUDE)
    val userLocationMarkerState = rememberMarkerState(key = "user_location_pin", position = defaultLocation)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultLocation, DefaultMapLocation.FULL_MAP_ZOOM)
    }
    val coroutineScope = rememberCoroutineScope()
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }
    val markerRegistry = remember { mutableStateMapOf<String, MarkerState>() }
    val snackbarHostState = remember { SnackbarHostState() }
    var mapLoaded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var hasCenteredOnUserLocation by remember { mutableStateOf(false) }
    var hasUsableMapViewport by remember { mutableStateOf(false) }
    var hasResolvedInitialLocation by remember { mutableStateOf(false) }
    var locationPermissionGranted by remember { mutableStateOf(isLocationPermissionGranted(context)) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        locationPermissionGranted = granted
        if (granted) {
            coroutineScope.launch {
                val currentLocation = getBestAvailableCurrentLocation(context)
                if (currentLocation != null) {
                    val latLng = LatLng(currentLocation.latitude, currentLocation.longitude)
                    userLocationMarkerState.position = latLng
                    hasCenteredOnUserLocation = true
                    hasUsableMapViewport = true
                    cameraPositionState.animate(
                        update = CameraUpdateFactory.newLatLngZoom(latLng, DefaultMapLocation.FULL_MAP_ZOOM),
                        durationMs = 700
                    )
                }
                hasResolvedInitialLocation = true
            }
        } else {
            hasResolvedInitialLocation = true
        }
    }

    LaunchedEffect(Unit) {
        if (isLocationPermissionGranted(context)) {
            locationPermissionGranted = true
            val currentLocation = getBestAvailableCurrentLocation(context)
            if (currentLocation != null) {
                val latLng = LatLng(currentLocation.latitude, currentLocation.longitude)
                userLocationMarkerState.position = latLng
                hasCenteredOnUserLocation = true
                hasUsableMapViewport = true
                cameraPositionState.position = CameraPosition.fromLatLngZoom(latLng, DefaultMapLocation.FULL_MAP_ZOOM)
            }
            hasResolvedInitialLocation = true
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    LaunchedEffect(cameraPositionState, mapLoaded, hasResolvedInitialLocation, hasUsableMapViewport) {
        if (!mapLoaded || !hasResolvedInitialLocation || !hasUsableMapViewport) return@LaunchedEffect
        snapshotFlow { cameraPositionState.isMoving }
            .distinctUntilChanged()
            .filter { !it }
            .debounce(320)
            .collectLatest {
                val viewport = mapViewportFromCamera(cameraPositionState)
                onViewportChanged(viewport)
            }
    }

    LaunchedEffect(mapLoaded, hasResolvedInitialLocation, hasUsableMapViewport) {
        if (mapLoaded && hasResolvedInitialLocation && hasUsableMapViewport) {
            onViewportChanged(mapViewportFromCamera(cameraPositionState))
        }
    }

    DisposableEffect(locationPermissionGranted, context) {
        if (!locationPermissionGranted || !isLocationPermissionGranted(context)) {
            onDispose { }
        } else {
            val fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)
            val locationRequest = LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                DefaultMapLocation.LOCATION_UPDATE_INTERVAL_MS
            )
                .setMinUpdateIntervalMillis(DefaultMapLocation.FASTEST_LOCATION_UPDATE_INTERVAL_MS)
                .setMinUpdateDistanceMeters(DefaultMapLocation.MIN_LOCATION_UPDATE_DISTANCE_METERS)
                .build()
            val locationCallback = object : LocationCallback() {
                override fun onLocationResult(locationResult: LocationResult) {
                    val latestLocation = locationResult.lastLocation ?: return
                    val latestLatLng = LatLng(latestLocation.latitude, latestLocation.longitude)
                    userLocationMarkerState.position = latestLatLng
                    hasUsableMapViewport = true
                    if (!hasCenteredOnUserLocation) {
                        hasCenteredOnUserLocation = true
                        coroutineScope.launch {
                            cameraPositionState.animate(
                                update = CameraUpdateFactory.newLatLngZoom(
                                    latestLatLng,
                                    DefaultMapLocation.FULL_MAP_ZOOM
                                ),
                                durationMs = 700
                            )
                        }
                    }
                    hasResolvedInitialLocation = true
                }
            }
            fusedLocationProviderClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
            onDispose {
                fusedLocationProviderClient.removeLocationUpdates(locationCallback)
            }
        }
    }

    val filteredVenues = remember(venues, searchQuery) {
        val withValidCoords = venues.filter { venue ->
            venue.latitude.isFinite() &&
                venue.longitude.isFinite() &&
                kotlin.math.abs(venue.latitude) <= 90.0 &&
                kotlin.math.abs(venue.longitude) <= 180.0
        }
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            withValidCoords
        } else {
            val lower = query.lowercase()
            withValidCoords.filter { venue ->
                venue.name.lowercase().contains(lower) ||
                    (venue.address?.lowercase()?.contains(lower) == true) ||
                    venue.type.lowercase().contains(lower) ||
                    (venue.types?.lowercase()?.contains(lower) == true)
            }
        }
    }

    val topPopularVenueIds = remember(filteredVenues) {
        filteredVenues
            .sortedWith(
                compareByDescending<Venue> { it.userRatingCount ?: 0 }
                    .thenByDescending { it.rating ?: 0.0 }
                    .thenBy { it.name }
            )
            .take(5)
            .map { it.id }
            .toSet()
    }

    LaunchedEffect(venues.size, filteredVenues.size, searchQuery) {
        Log.d(
            "NightLifeMapScreen",
            "markerPipeline venues=${venues.size} filtered=${filteredVenues.size} searchQuery='${searchQuery.trim()}'"
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.map_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = NightLifeStyle.TextPrimary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = NightLifeStyle.Surface,
                    titleContentColor = NightLifeStyle.TextPrimary,
                    actionIconContentColor = NightLifeStyle.TextSecondary
                ),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                            tint = NightLifeStyle.TextSecondary
                        )
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(
                containerColor = NightLifeStyle.Surface
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateToHome) {
                        Icon(
                            Icons.Filled.Home,
                            contentDescription = stringResource(R.string.nav_home),
                            tint = if (currentPage == 0) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToChats ) {
                        Icon(
                            Icons.Filled.Email,
                            contentDescription = stringResource(R.string.nav_chats),
                            tint = if (currentPage == 1) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(
                            imageVector = Icons.Filled.Place,
                            contentDescription = stringResource(R.string.nav_map),
                            tint = if (currentPage == 2) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToStore) {
                        Icon(
                            Icons.Filled.ShoppingCart,
                            contentDescription = stringResource(R.string.nav_store),
                            tint = if (currentPage == 3) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = stringResource(R.string.nav_profile),
                            tint = if (currentPage == 4) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NightLifeStyle.ScreenBackground)
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = locationPermissionGranted),
                uiSettings = MapUiSettings(zoomControlsEnabled = false),
                onMapLoaded = { mapLoaded = true }
            ) {
                if (hasCenteredOnUserLocation) {
                    Marker(
                        state = userLocationMarkerState,
                        title = stringResource(R.string.map_user_location_title),
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                    )
                }

                filteredVenues.forEach { venue ->
                    key(venue.id) {
                        VenueMapMarker(
                            venue = venue,
                            isTopPopular = topPopularVenueIds.contains(venue.id),
                            markerRegistry = markerRegistry,
                            onOpenBarDetails = onOpenBarDetails
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MapZoomButton(label = "+") {
                    coroutineScope.launch {
                        cameraPositionState.animate(
                            update = CameraUpdateFactory.zoomIn(),
                            durationMs = 250
                        )
                    }
                }
                MapZoomButton(label = "-") {
                    coroutineScope.launch {
                        cameraPositionState.animate(
                            update = CameraUpdateFactory.zoomOut(),
                            durationMs = 250
                        )
                    }
                }
            }
            if (hasResolvedInitialLocation && !hasCenteredOnUserLocation) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 92.dp)
                        .background(Color.White.copy(alpha = 0.92f))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.map_location_unavailable_label),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFF1E293B)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (searchExpanded) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                val normalizedMapSearchQuery = searchQuery.trim()
                                if (normalizedMapSearchQuery.isEmpty()) return@KeyboardActions
                                coroutineScope.launch {
                                    if (filteredVenues.size == 1) {
                                        val matchedVenue = filteredVenues.first()
                                        val markerState = markerRegistry[matchedVenue.id]
                                        val target = LatLng(matchedVenue.latitude, matchedVenue.longitude)
                                        cameraPositionState.animate(
                                            update = CameraUpdateFactory.newLatLngZoom(target, 17f),
                                            durationMs = 650
                                        )
                                        hasUsableMapViewport = true
                                        markerState?.showInfoWindow()
                                        onViewportChanged(mapViewportFromCamera(cameraPositionState))
                                        keyboardController?.hide()
                                        return@launch
                                    }
                                    resolveMapSearch(normalizedMapSearchQuery).fold(
                                        onSuccess = { (latLng, zoom) ->
                                            cameraPositionState.animate(
                                                update = CameraUpdateFactory.newLatLngZoom(latLng, zoom),
                                                durationMs = 900
                                            )
                                            hasUsableMapViewport = true
                                            onViewportChanged(mapViewportFromCamera(cameraPositionState))
                                            searchQuery = ""
                                            keyboardController?.hide()
                                        },
                                        onFailure = {
                                            snackbarHostState.showSnackbar(context.getString(R.string.map_search_not_found))
                                        }
                                    )
                                }
                            }
                        ),
                        placeholder = { Text(stringResource(R.string.map_search_placeholder)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.map_search_content_description))
                        },
                        trailingIcon = {
                            IconButton(onClick = {
                                if (searchQuery.isNotBlank()) {
                                    searchQuery = ""
                                } else {
                                    searchExpanded = false
                                    keyboardController?.hide()
                                }
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.map_close_search_content_description))
                            }
                        }
                    )
                } else {
                    Surface(
                        onClick = { searchExpanded = true },
                        color = Color.White,
                        tonalElevation = 4.dp,
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.map_open_search_content_description),
                                tint = NightLifeStyle.Accent
                            )
                            Text(
                                text = stringResource(R.string.map_collapsed_search_label),
                                modifier = Modifier.padding(start = 10.dp),
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapZoomButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = NightLifeStyle.Surface.copy(alpha = 0.94f),
        shadowElevation = 6.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = NightLifeStyle.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

internal fun mapViewportFromCamera(cameraPositionState: CameraPositionState): MapViewport {
    val bounds = cameraPositionState.projection?.visibleRegion?.latLngBounds
    val pos = cameraPositionState.position.target
    if (bounds != null) {
        val sw = bounds.southwest
        val ne = bounds.northeast
        val minLat = minOf(sw.latitude, ne.latitude)
        val maxLat = maxOf(sw.latitude, ne.latitude)
        val minLng = minOf(sw.longitude, ne.longitude)
        val maxLng = maxOf(sw.longitude, ne.longitude)
        return MapViewport(
            centerLat = (minLat + maxLat) / 2.0,
            centerLng = (minLng + maxLng) / 2.0,
            minLat = minLat,
            maxLat = maxLat,
            minLng = minLng,
            maxLng = maxLng
        )
    }
    return fallbackViewportFromZoom(pos, cameraPositionState.position.zoom)
}

internal fun isLocationPermissionGranted(context: Context): Boolean {
    val hasFine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return hasFine || hasCoarse
}

@SuppressLint("MissingPermission")
internal suspend fun getBestAvailableCurrentLocation(context: Context): Location? {
    if (!isLocationPermissionGranted(context)) return null
    val fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)
    val activeLocation = withTimeoutOrNull(DefaultMapLocation.CURRENT_LOCATION_TIMEOUT_MS) {
        runCatching {
            val cancellationTokenSource = CancellationTokenSource()
            fusedLocationProviderClient
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellationTokenSource.token)
                .await()
        }.getOrNull()
    }
    if (activeLocation != null) return activeLocation

    val fusedLastLocation = runCatching {
        fusedLocationProviderClient.lastLocation.await()
    }.getOrNull()
    if (fusedLastLocation != null) return fusedLastLocation

    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    return providers
        .mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }
        .minByOrNull { it.accuracy }
}

internal fun fallbackViewportFromZoom(target: LatLng, zoom: Float): MapViewport {
    val boundedZoom = zoom.toDouble().coerceIn(4.0, 21.0)
    // Approximate a phone viewport half-size in pixels when map projection is temporarily unavailable.
    val halfViewportPx = 450.0
    val latRad = Math.toRadians(target.latitude)
    val cosLat = cos(latRad).coerceAtLeast(0.2)
    val metersPerPixel = 156543.03392 * cosLat / 2.0.pow(boundedZoom)
    val halfHeightMeters = metersPerPixel * halfViewportPx
    val halfWidthMeters = metersPerPixel * halfViewportPx

    val metersPerDegreeLat = 111320.0
    val metersPerDegreeLng = metersPerDegreeLat * cosLat
    val latHalf = (halfHeightMeters / metersPerDegreeLat).coerceAtLeast(0.003)
    val lngHalf = (halfWidthMeters / metersPerDegreeLng).coerceAtLeast(0.003)

    return MapViewport(
        centerLat = target.latitude,
        centerLng = target.longitude,
        minLat = target.latitude - latHalf,
        maxLat = target.latitude + latHalf,
        minLng = target.longitude - lngHalf,
        maxLng = target.longitude + lngHalf
    )
}

@Composable
private fun VenueMapMarker(
    venue: Venue,
    isTopPopular: Boolean,
    markerRegistry: MutableMap<String, MarkerState>,
    onOpenBarDetails: (String) -> Unit
) {
    val venuePosition = LatLng(venue.latitude, venue.longitude)
    val state = rememberMarkerState(key = venue.id, position = venuePosition)
    LaunchedEffect(venue.latitude, venue.longitude) {
        state.position = LatLng(venue.latitude, venue.longitude)
    }
    DisposableEffect(venue.id, state) {
        markerRegistry[venue.id] = state
        onDispose {
            if (markerRegistry[venue.id] === state) {
                markerRegistry.remove(venue.id)
            }
        }
    }
    val markerHue = if (isTopPopular) {
        BitmapDescriptorFactory.HUE_RED
    } else {
        BitmapDescriptorFactory.HUE_VIOLET
    }
    val ratingLabel = venue.rating?.toString() ?: stringResource(R.string.map_rating_not_available)
    Marker(
        state = state,
        title = venue.name,
        snippet = stringResource(R.string.map_marker_snippet_format, venue.type, ratingLabel, venue.userRatingCount ?: 0),
        onClick = {
            onOpenBarDetails(venue.id)
            false
        },
        icon = BitmapDescriptorFactory.defaultMarker(markerHue)
    )
}
