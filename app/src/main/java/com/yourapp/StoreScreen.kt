package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "there is an existing homeScreen kt and mainActivity should use it instead of the xml in layout"
//         → Added imports, Material3 APIs (TopAppBar, Card, Scaffold, FAB), and fixed icons so MainActivity can use NightLifeHomeScreen.
// Prompt: "no instead of the xml make the homescreen kotlin the home page" → Home screen is this Compose screen (not activity_home.xml).

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.BottomAppBar
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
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
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yourapp.Friend

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeStoreScreen(
    mockFriends: List<Friend>,
    currentPage: Int = 3,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {}

) {
    var selectedTab by remember { mutableStateOf(1) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NightLife", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                actions = {
                    IconButton(onClick = { }) {
                        Icon(Icons.Filled.Notifications, contentDescription = "Notifications")
                    }
                }
            )
        },

        bottomBar = {
            BottomAppBar(
                containerColor = Color.White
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
                            tint = if (currentPage == 0) Color(0xFF7C3AED) else Color.Gray
                        )
                    }

                    IconButton(onClick = onNavigateToChats ) {
                        Icon(
                            Icons.Filled.Email,
                            contentDescription = "Chats",
                            tint = if (selectedTab == 1) Color(0xFF7C3AED) else Color.Gray
                        )
                    }

                    IconButton(onClick = onNavigateToMap) {
                        Icon(
                            imageVector = Icons.Filled.Place,
                            contentDescription = "Map",
                            tint = if (currentPage == 2) Color(0xFF7C3AED) else Color.Blue
                        )
                    }

                    IconButton(onClick = onNavigateToStore) {
                        Icon(
                            Icons.Filled.ShoppingCart,
                            contentDescription = "Store",
                            tint = if (currentPage == 3) Color(0xFF7C3AED) else Color.Gray
                        )
                    }

                    IconButton(onClick = onNavigateToProfile) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = "Profile",
                            tint = if (currentPage == 4) Color(0xFF7C3AED) else Color.Gray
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
                .background(Color(0xFFF1F5F9))
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    "This is the Store screen",
                    color = Color(0xFFE0E7FF),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            }
        }
    }
}