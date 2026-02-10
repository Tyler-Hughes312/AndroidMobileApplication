package com.yourapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.User
import com.yourapp.repository.UserRepository
import com.yourapp.ui.theme.AndroidNightlifeAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AndroidNightlifeAppTheme(dynamicColor = false) {
                NightLifeHomeScreen(
                    mockBars = mockBars(),
                    mockFriends = mockFriends(),
                    mapImageRes = R.drawable.map_placeholder
                )
            }
        }
        insertSampleUserIfNeeded()
    }

    private fun mockBars() = listOf(
        Bar(1, "The Night Owl", R.drawable.map_placeholder, 4.5, "0.2 mi", listOf("Bar", "Live Music"), "Busy"),
        Bar(2, "Downtown Lounge", R.drawable.map_placeholder, 4.2, "0.5 mi", listOf("Bar", "Dance"), "Moderate"),
        Bar(3, "Velvet Room", R.drawable.map_placeholder, 4.8, "0.3 mi", listOf("Bar", "Cocktails"), "Very Busy")
    )

    private fun mockFriends() = listOf(
        Friend(1, "Alex", R.drawable.ic_avatar_placeholder),
        Friend(2, "Sam", R.drawable.ic_avatar_placeholder),
        Friend(3, "Jordan", R.drawable.ic_avatar_placeholder)
    )

    private fun insertSampleUserIfNeeded() {
        val app = application as? NightlifeApplication ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val repo = app.userRepository
                if (repo.getAllUsers().isEmpty()) {
                    insertMockUsers(repo)
                }
            } catch (_: Exception) { }
        }
    }

    private suspend fun insertMockUsers(repo: UserRepository) {
        val now = System.currentTimeMillis()
        val mockUsers = listOf(
            User(UUID.randomUUID(), "alex@example.com", "", "Alex", false, "standard", now, now),
            User(UUID.randomUUID(), "sam@example.com", "", "Sam", false, "standard", now, now),
            User(UUID.randomUUID(), "jordan@example.com", "", "Jordan", false, "standard", now, now)
        )
        mockUsers.forEach { repo.addUser(it) }
    }
}
