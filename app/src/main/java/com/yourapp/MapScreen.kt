package com.yourapp

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.BottomAppBar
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.yourapp.model.Venue
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.yourapp.ui.theme.NightLifeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeMapScreen(
    venues: List<Venue> = emptyList(),
    currentPage: Int = 2,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenBarDetails: (String) -> Unit = {}
) {
    // Nashville Broadway coordinates
    val defaultLocation = LatLng(36.1612, -86.7775)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultLocation, 15f)
    }
    val coroutineScope = rememberCoroutineScope()
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFocusRequester = remember { FocusRequester() }
    val markerStates = remember { mutableStateMapOf<String, MarkerState>() }

    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val filteredVenues = remember(venues, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            venues
        } else {
            val lower = query.lowercase()
            venues.filter { venue ->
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NightLife Map", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Notifications")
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
                            contentDescription = "Home",
                            tint = if (currentPage == 0) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToChats ) {
                        Icon(
                            Icons.Filled.Email,
                            contentDescription = "Chats",
                            tint = if (currentPage == 1) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(
                            imageVector = Icons.Filled.Place,
                            contentDescription = "Map",
                            tint = if (currentPage == 2) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToStore) {
                        Icon(
                            Icons.Filled.ShoppingCart,
                            contentDescription = "Store",
                            tint = if (currentPage == 3) NightLifeStyle.Accent else NightLifeStyle.NavInactive
                        )
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = "Profile",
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
                cameraPositionState = cameraPositionState
            ) {
                // User location pin (Nashville)
                Marker(
                    state = MarkerState(position = defaultLocation),
                    title = "You are here (Broadway, Nashville)",
                    icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                )

                filteredVenues.forEach { venue ->
                    val venuePosition = LatLng(venue.latitude, venue.longitude)
                    val markerState = markerStates.getOrPut(venue.id) { MarkerState(position = venuePosition) }
                    markerState.position = venuePosition
                    val markerHue = if (topPopularVenueIds.contains(venue.id)) {
                        BitmapDescriptorFactory.HUE_RED
                    } else {
                        BitmapDescriptorFactory.HUE_VIOLET
                    }
                    Marker(
                        state = markerState,
                        title = venue.name,
                        snippet = "${venue.type} • Rating: ${venue.rating ?: "N/A"} • Ratings: ${venue.userRatingCount ?: 0}",
                        onClick = {
                            onOpenBarDetails(venue.id)
                            false
                        },
                        icon = BitmapDescriptorFactory.defaultMarker(markerHue)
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
                                if (filteredVenues.size == 1) {
                                    val matchedVenue = filteredVenues.first()
                                    val markerState = markerStates[matchedVenue.id]
                                    coroutineScope.launch {
                                        val target = LatLng(matchedVenue.latitude, matchedVenue.longitude)
                                        cameraPositionState.animate(
                                            update = CameraUpdateFactory.newLatLngZoom(target, 17f),
                                            durationMs = 650
                                        )
                                        markerState?.showInfoWindow()
                                    }
                                    keyboardController?.hide()
                                }
                            }
                        ),
                        placeholder = { Text("Search bars, clubs, streets...") },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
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
                                Icon(Icons.Filled.Close, contentDescription = "Close search")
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
                                contentDescription = "Open search",
                                tint = NightLifeStyle.Accent
                            )
                            Text(
                                text = "Search places",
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
