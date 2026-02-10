package com.yourapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.lifecycleScope
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.User
import com.yourapp.ui.theme.AndroidNightlifeAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        insertSampleUserIfNeeded()

        setContent {
            AndroidNightlifeAppTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Greeting(
                        name = "Android",
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    private fun insertSampleUserIfNeeded() {
        val app = application as? NightlifeApplication ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val repo = app.userRepository
            if (repo.getAllUsers().isEmpty()) {
                val now = System.currentTimeMillis()
                repo.addUser(
                    User(
                        id = UUID.randomUUID(),
                        email = "sample@example.com",
                        passwordHash = "",
                        displayName = "Sample User",
                        isPrivate = false,
                        userType = "standard",
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = (context.applicationContext as? NightlifeApplication)?.userRepository
    var user by remember { mutableStateOf<User?>(null) }

    LaunchedEffect(repo) {
        repo?.let {
            user = it.getUserByEmail("sample@example.com")
        }
    }

    Text(
        text = user?.displayName ?: user?.email ?: "No user",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    AndroidNightlifeAppTheme {
        Greeting("Android")
    }
}
