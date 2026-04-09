package com.yourapp

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.BottomAppBar
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.yourapp.model.Venue
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.Friend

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
    onOpenSettings: () -> Unit = {}
) {
    val defaultLocation = LatLng(37.7749, -122.4194) // San Francisco
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultLocation, 12f)
    val context = LocalContext.current
    val appData = LocalAppData.current
    val venueRepo = (context.applicationContext as? NightlifeApplication)?.venueRepository
    val venues = appData.venues

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasLocationPermission = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NightLife Map", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(containerColor = Color.White) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateToHome) {
                        Icon(Icons.Filled.Home, contentDescription = "Home", tint = if (currentPage == 0) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToChats ) {
                        Icon(
                            Icons.Filled.Email,
                            contentDescription = "Chats",
                            tint = if (currentPage == 1) Color(0xFF7C3AED) else Color.Gray
                        )
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(
                            imageVector = Icons.Filled.Place,
                            contentDescription = "Map",
                            tint = if (currentPage == 2) Color(0xFF7C3AED) else Color.Gray
                        )
                    IconButton(onClick = onNavigateToChats) {
                        Icon(Icons.Filled.Email, contentDescription = "Chats", tint = if (currentPage == 1) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(Icons.Filled.Place, contentDescription = "Map", tint = if (currentPage == 2) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToStore) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = "Store", tint = if (currentPage == 3) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Filled.Person, contentDescription = "Profile", tint = if (currentPage == 4) Color(0xFF7C3AED) else Color.Gray)
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF1F5F9))
        ) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState
            ) {
                venues.forEach { venue ->
                    Marker(
                        state = MarkerState(position = LatLng(venue.latitude, venue.longitude)),
                        title = venue.name,
                        snippet = venue.address
                    )
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            if (hasLocationPermission) {
                val nyc = LatLng(40.7128, -74.0060)
                val cameraPositionState = rememberCameraPositionState {
                    position = CameraPosition.fromLatLngZoom(nyc, 13f)
                }

                LaunchedEffect(Unit) {
                    venueRepo?.fetchNearbyVenues(nyc.latitude, nyc.longitude)
                }

                GoogleMap(
                    modifier = Modifier.fillMaxSize(),
                    cameraPositionState = cameraPositionState
                ) {
                    venues.forEach { venue ->
                        Marker(
                            state = MarkerState(position = LatLng(venue.latitude, venue.longitude)),
                            title = venue.name,
                            snippet = venue.address
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(onClick = {
                        launcher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }) {
                        Text("Request Location Permission")
                    }
                }
            }
        }
    }
}
