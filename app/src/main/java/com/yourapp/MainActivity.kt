package com.yourapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.Venue
import com.yourapp.ui.theme.AndroidNightlifeAppTheme
import com.yourapp.viewmodel.VenueViewModel
import com.yourapp.viewmodel.VenueViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        setContent {
            AndroidNightlifeAppTheme {
                val app = LocalContext.current.applicationContext as NightlifeApplication
                val viewModel: VenueViewModel = viewModel(
                    factory = VenueViewModelFactory(app.venueRepository)
                )
                
                VenueScreen(viewModel)
            }
        }
    }
}

@Composable
fun VenueScreen(viewModel: VenueViewModel) {
    val context = LocalContext.current
    val venues by viewModel.venues.collectAsState()
    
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

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            if (hasLocationPermission) {
                // Initialize location (hardcoded NYC for demo purposes)
                val nyc = LatLng(40.7128, -74.0060)
                
                LaunchedEffect(Unit) {
                    viewModel.onLocationUpdated(nyc.latitude, nyc.longitude)
                }

                VenueMap(venues, nyc, modifier = Modifier.weight(1f))
                VenueList(venues, modifier = Modifier.weight(1f))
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

@Composable
fun VenueMap(venues: List<Venue>, center: LatLng, modifier: Modifier = Modifier) {
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(center, 13f)
    }

    GoogleMap(
        modifier = modifier,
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
}

@Composable
fun VenueList(venues: List<Venue>, modifier: Modifier = Modifier) {
    LazyColumn(modifier = modifier.fillMaxWidth()) {
        items(venues) { venue ->
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = venue.name, style = MaterialTheme.typography.titleLarge)
                Text(text = venue.address ?: "No address", style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
        }
    }
}
