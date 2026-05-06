package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "there is an existing homeScreen kt and mainActivity should use it instead of the xml in layout"
//         → Added imports, Material3 APIs (TopAppBar, Card, Scaffold, FAB), and fixed icons so MainActivity can use NightLifeHomeScreen.
// Prompt: "no instead of the xml make the homescreen kotlin the home page" → Home screen is this Compose screen (not activity_home.xml).
// Prompt: "fix the navigation for on the home screen where it says where your friends are going it should navigate to another screen that is a friends feed screen. Do not implement yet just fix navigation"
//         → Social card onClick = onNavigateToFriendsFeed; added onNavigateToFriendsFeed parameter.
// Prompt: "Clean up any hard coded strings we still have left over, as well as any redundant code"
//         → Replaced repeated UI text with string resources, reused shared map defaults/style constants, and removed duplicate display logic.

import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.BottomAppBar
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.yourapp.model.Bar
import com.yourapp.model.Friend
import com.yourapp.ui.theme.NightLifeStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeHomeScreen(
    mockBars: List<Bar>,
    mockFriends: List<Friend>,
    checkedInFriendNames: Set<String> = emptySet(),
    mapImageRes: Int,
    currentPage: Int = 0,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToFriendsFeed: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onMiniMapViewportChanged: (com.yourapp.viewmodel.MapViewport) -> Unit = {},
    onOpenBarDetails: (String) -> Unit = {}
) {
    var selectedTab by remember { mutableStateOf(0) }
    val visibleTopSpotIds = remember { mutableStateListOf<Int>() }
    val topBars = topSpotsForDisplay(mockBars)
    
    // Fallback coordinates used only when device location is unavailable.
    val fallbackLocation = LatLng(DefaultMapLocation.LATITUDE, DefaultMapLocation.LONGITUDE)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(fallbackLocation, DefaultMapLocation.HOME_MAP_ZOOM)
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val userLocationMarkerState = remember { MarkerState(position = fallbackLocation) }
    var locationPermissionGranted by remember { mutableStateOf(isLocationPermissionGranted(context)) }
    var hasResolvedHomeLocation by remember { mutableStateOf(false) }
    var hasHomeLocation by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (isLocationPermissionGranted(context)) {
            locationPermissionGranted = true
            val currentLocation = getBestAvailableCurrentLocation(context)
            if (currentLocation != null) {
                val latLng = LatLng(currentLocation.latitude, currentLocation.longitude)
                userLocationMarkerState.position = latLng
                hasHomeLocation = true
                cameraPositionState.position = CameraPosition.fromLatLngZoom(latLng, DefaultMapLocation.HOME_MAP_ZOOM)
                onMiniMapViewportChanged(fallbackViewportFromZoom(latLng, DefaultMapLocation.HOME_MAP_ZOOM))
            }
        }
        hasResolvedHomeLocation = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.brand_name), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = NightLifeStyle.TextPrimary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.action_settings), tint = NightLifeStyle.TextSecondary)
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
                            tint = if (currentPage == 0) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToChats) {
                        Icon(
                            Icons.Filled.Email,
                            contentDescription = stringResource(R.string.nav_chats),
                            tint = if (currentPage == 1) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToMap) {
                        Icon(
                            imageVector = Icons.Filled.Place,
                            contentDescription = stringResource(R.string.nav_map),
                            tint = if (currentPage == 2) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToStore) {
                        Icon(
                            Icons.Filled.ShoppingCart,
                            contentDescription = stringResource(R.string.nav_store),
                            tint = if (currentPage == 3) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                        )
                    }

                    IconButton(onClick = onNavigateToProfile) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = stringResource(R.string.nav_profile),
                            tint = if (currentPage == 4) NightLifeStyle.Cyan else NightLifeStyle.NavInactive
                        )
                    }
                }
            }
        }
    ) { paddingValues ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .background(NightLifeStyle.ScreenBackground)
        ) {

            Spacer(modifier = Modifier.height(16.dp))

            // Friends/Social Card — navigates to friends feed (where your friends are going)
            Card(
                onClick = onNavigateToFriendsFeed,
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .border(1.dp, NightLifeStyle.Accent.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.home_social_label), color = NightLifeStyle.CyanSoft, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.home_friends_going_title), color = NightLifeStyle.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    val checkedInFriends = remember(mockFriends, checkedInFriendNames) {
                        mockFriends.filter { checkedInFriendNames.contains(it.name) }
                    }
                    val visibleCheckedInFriends = checkedInFriends.take(5)
                    val shouldShowOverflowCount = checkedInFriends.size > 5

                    Row(
                        modifier = Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy((-12).dp)
                    ) {
                        visibleCheckedInFriends.forEach { friend ->
                            AsyncImage(
                                model = friend.avatarRes,
                                contentDescription = friend.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(NightLifeStyle.MutedSurface)
                                    .border(2.dp, NightLifeStyle.Cyan, CircleShape)
                            )
                        }

                        if (shouldShowOverflowCount) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, NightLifeStyle.Cyan, CircleShape)
                                    .background(NightLifeStyle.AccentDeep),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "5+",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Explore Map Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .padding(horizontal = 16.dp)
                    .border(1.dp, NightLifeStyle.Cyan.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        properties = MapProperties(isMyLocationEnabled = locationPermissionGranted),
                        uiSettings = MapUiSettings(
                            zoomControlsEnabled = false,
                            scrollGesturesEnabled = false,
                            zoomGesturesEnabled = false,
                            tiltGesturesEnabled = false,
                            rotationGesturesEnabled = false
                        )
                    ) {
                        if (locationPermissionGranted && hasResolvedHomeLocation && hasHomeLocation) {
                            Marker(
                                state = userLocationMarkerState,
                                title = stringResource(R.string.home_current_location_marker_title),
                                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                            )
                        }
                    }
                    
                    // Transparent overlay to capture click events reliably
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onNavigateToMap() }
                    )

                    // "You are here" label box
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                            .background(NightLifeStyle.Surface.copy(alpha = 0.92f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = NightLifeStyle.Cyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                stringResource(
                                    if (locationPermissionGranted && hasResolvedHomeLocation) {
                                        if (hasHomeLocation) R.string.home_current_location_label else R.string.home_location_unavailable_label
                                    } else R.string.home_location_unavailable_label
                                ),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = NightLifeStyle.TextPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Top Spots RecyclerView equivalent
            Text(
                stringResource(R.string.home_top_spots_title),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = NightLifeStyle.TextPrimary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
            )

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LaunchedEffect(topBars.map { it.id }) {
                    visibleTopSpotIds.clear()
                    topBars.forEachIndexed { index, bar ->
                        kotlinx.coroutines.delay(topSpotEnterDelayMs(index).toLong())
                        visibleTopSpotIds.add(bar.id)
                    }
                }
                topBars.forEach { bar ->
                    AnimatedVisibility(
                        visible = visibleTopSpotIds.contains(bar.id),
                        enter = fadeIn(animationSpec = tween(durationMillis = 180)) +
                            scaleIn(
                                initialScale = 0.92f,
                                animationSpec = tween(durationMillis = 220)
                            ) +
                            expandVertically(animationSpec = tween(durationMillis = 220))
                    ) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = NightLifeStyle.CardSurface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, NightLifeStyle.Accent.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
                                .clickable(enabled = !bar.venueId.isNullOrBlank()) {
                                    bar.venueId?.let(onOpenBarDetails)
                                }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(NightLifeStyle.MutedSurface)
                                ) {
                                    if (!bar.taggedPostImageUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = bar.taggedPostImageUrl,
                                            contentDescription = stringResource(
                                                R.string.home_tagged_post_content_description_format,
                                                bar.name
                                            ),
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .background(NightLifeStyle.Surface.copy(alpha = 0.95f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                            .align(Alignment.TopStart)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Star, contentDescription = null, tint = NightLifeStyle.Warning, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text("${bar.rating}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(bar.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = NightLifeStyle.TextPrimary)
                                    }
                                    bar.friendCheckinSummary?.let { summary ->
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = summary,
                                            fontSize = 11.sp,
                                            color = NightLifeStyle.TextSecondary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        bar.tags.forEach { tag ->
                                            Text(tag, fontSize = 10.sp, color = NightLifeStyle.CyanSoft,
                                                modifier = Modifier
                                                    .background(NightLifeStyle.MutedSurface, RoundedCornerShape(8.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (bar.status in listOf(VenueCrowdStatuses.BUSY, VenueCrowdStatuses.VERY_BUSY)) {
                                                        NightLifeStyle.Success
                                                    } else {
                                                        NightLifeStyle.Warning
                                                    }
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(bar.status, fontSize = 10.sp, color = NightLifeStyle.TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun topSpotsForDisplay(mockBars: List<Bar>): List<Bar> = mockBars.take(10)

internal fun topSpotEnterDelayMs(index: Int): Int = (index * 55).coerceAtLeast(0)
