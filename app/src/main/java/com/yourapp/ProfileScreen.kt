package com.yourapp

// -------- AI usage (prompts) --------
// Prompt: "there is an existing homeScreen kt and mainActivity should use it instead of the xml in layout"
//         → Added imports, Material3 APIs (TopAppBar, Card, Scaffold, FAB), and fixed icons so MainActivity can use NightLifeHomeScreen.
// Prompt: "no instead of the xml make the homescreen kotlin the home page" → Home screen is this Compose screen (not activity_home.xml).
// Prompt: "profile backend plan" → Profile UI now reads ProfileViewModel state and exposes callbacks for followers/following/post-detail navigation.
// Prompt (Agent 6, PROFILE_PAGE_BACKEND_PLAN.md):
//   MainActivity profile tab wiring passes profileUserId + callbacks and renders sub-screens (followers/following/post detail),
//   so this file provides profile, followers, following, and post detail composables with back-compatible navigation callbacks.
// Prompt excerpt recorded (PROFILE_PAGE_BACKEND_PLAN.md Agent 5):
//   - Get ProfileViewModel via ProfileViewModelFactory(application) and call loadProfile(profileUserId) in LaunchedEffect.
//   - Render header, stats, followers/following list views, 3-column posts grid, and post detail with clearPostDetail on back.

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.storage.FirebaseStorage
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.Friend
import androidx.compose.runtime.produceState
import com.yourapp.model.Venue
import com.yourapp.viewmodel.ProfileViewModel
import com.yourapp.viewmodel.ProfileViewModelFactory
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfileScreen(
    mockFriends: List<Friend> = emptyList(),
    profileUserId: String?,
    currentUserId: String? = null,
    currentPage: Int = 4,
    onOpenFollowers: () -> Unit = {},
    onOpenFollowing: () -> Unit = {},
    onOpenPostDetail: (Long) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenBarDetails: (String) -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as NightlifeApplication
    val appData = LocalAppData.current
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(app))
    val profileUser = viewModel.profileUser.collectAsState(initial = null).value
    val posts = viewModel.postsWithCover.collectAsState(initial = emptyList()).value
    val postCount = viewModel.postCount.collectAsState(initial = 0).value
    val followerCount = viewModel.followerCount.collectAsState(initial = 0).value
    val followingCount = viewModel.followingCount.collectAsState(initial = 0).value
    val activeVenue by produceState<Venue?>(initialValue = null, profileUserId, appData.venues) {
        value = withContext(Dispatchers.IO) {
            if (profileUserId.isNullOrBlank()) {
                null
            } else {
                val latestGoing = app
                    .goingRepository
                    .getByUserId(profileUserId)
                    .maxByOrNull { it.createdAt }
                appData.venues.firstOrNull { it.id == latestGoing?.venueId }
            }
        }
    }
    val scope = rememberCoroutineScope()

    var showAddPostSheet by remember { mutableStateOf(false) }
    val canCreatePost = !currentUserId.isNullOrBlank() && currentUserId == profileUserId

    LaunchedEffect(profileUserId) {
        if (!profileUserId.isNullOrBlank()) viewModel.loadProfile(profileUserId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NightLife", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        floatingActionButton = {
            if (canCreatePost) {
                FloatingActionButton(
                    onClick = { showAddPostSheet = true },
                    containerColor = Color(0xFF7C3AED),
                    contentColor = Color.White
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add post")
                }
            }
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
                            tint = if (currentPage == 1) Color(0xFF7C3AED) else Color.Gray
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF1F5F9))
        ) {
            item {
                Column(modifier = Modifier.padding(24.dp)) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(Color(0xFFE2E8F0), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = (profileUser?.displayName?.firstOrNull()?.uppercase() ?: "P"),
                            color = Color(0xFF334155),
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    val displayName = profileUser?.displayName
                        ?: profileUser?.email?.substringBefore("@")
                        ?: "Profile"
                    val subtitle = if (profileUserId != null && profileUserId == currentUserId) {
                        "This is your profile"
                    } else {
                        "User profile"
                    }
                    Text(
                        text = displayName,
                        color = Color(0xFF1E293B),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        color = Color.Gray,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    profileUser?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                        Text(
                            text = bio,
                            color = Color(0xFF475569),
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = postCount.toString(), fontWeight = FontWeight.Bold, color = Color(0xFF1E293B))
                        Text(text = "Posts", color = Color.Gray, fontSize = 12.sp)
                    }
                    Button(onClick = onOpenFollowers) {
                        Text("$followerCount followers")
                    }
                    Button(onClick = onOpenFollowing) {
                        Text("$followingCount following")
                    }
                }
            }
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .background(Color(0xFF6366F1), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Where they are going tonight",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (activeVenue == null) {
                        Text(
                            text = "No spots selected for tonight yet.",
                            color = Color(0xFFE0E7FF),
                            fontSize = 13.sp
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeVenue!!.name,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = activeVenue!!.address ?: "Address unavailable",
                                    color = Color(0xFFE0E7FF),
                                    fontSize = 12.sp
                                )
                            }
                            Button(onClick = { onOpenBarDetails(activeVenue!!.id) }) {
                                Text("Open")
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    text = "Posts",
                    color = Color(0xFF1E293B),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp)
                )
            }
            if (posts.isEmpty()) {
                item {
                    Text(
                        text = "No posts yet.",
                        color = Color.Gray,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(posts.chunked(3)) { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { postWithCover ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .background(Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                                    .clickable { onOpenPostDetail(postWithCover.post.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                BackendPhoto(
                                    source = postWithCover.coverPhotoUrl,
                                    contentDescription = "Post cover photo",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                        }
                        repeat(3 - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showAddPostSheet && canCreatePost && !currentUserId.isNullOrBlank()) {
        AddPostSheet(
            onDismiss = { showAddPostSheet = false },
            onSubmit = { caption, selectedImageUri ->
                scope.launch {
                    val storedPath = uploadPhotoToFirebaseStorage(
                        context = app,
                        sourceUri = selectedImageUri,
                        userId = currentUserId ?: ""
                    )
                    viewModel.createPost(
                        profileUserId = currentUserId,
                        caption = caption,
                        storedImagePath = storedPath
                    ) { created ->
                        if (created) showAddPostSheet = false
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfileFollowersScreen(
    profileUserId: String?,
    currentPage: Int = 4,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as Application
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(app))
    val followers = viewModel.followers.collectAsState(initial = emptyList()).value
    LaunchedEffect(profileUserId) {
        if (!profileUserId.isNullOrBlank()) viewModel.loadProfile(profileUserId)
    }
    ProfileUsersListScaffold(
        title = "Followers",
        users = followers,
        currentPage = currentPage,
        onBack = onBack,
        onOpenUserProfile = onOpenUserProfile,
        onNavigateToHome = onNavigateToHome,
        onNavigateToChats = onNavigateToChats,
        onNavigateToMap = onNavigateToMap,
        onNavigateToStore = onNavigateToStore,
        onNavigateToProfile = onNavigateToProfile,
        onOpenSettings = onOpenSettings
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfileFollowingScreen(
    profileUserId: String?,
    currentPage: Int = 4,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as Application
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(app))
    val following = viewModel.following.collectAsState(initial = emptyList()).value
    LaunchedEffect(profileUserId) {
        if (!profileUserId.isNullOrBlank()) viewModel.loadProfile(profileUserId)
    }
    ProfileUsersListScaffold(
        title = "Following",
        users = following,
        currentPage = currentPage,
        onBack = onBack,
        onOpenUserProfile = onOpenUserProfile,
        onNavigateToHome = onNavigateToHome,
        onNavigateToChats = onNavigateToChats,
        onNavigateToMap = onNavigateToMap,
        onNavigateToStore = onNavigateToStore,
        onNavigateToProfile = onNavigateToProfile,
        onOpenSettings = onOpenSettings
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeProfilePostDetailScreen(
    profileUserId: String?,
    postId: Long,
    currentPage: Int = 4,
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val app = LocalContext.current.applicationContext as Application
    val viewModel: ProfileViewModel = viewModel(factory = ProfileViewModelFactory(app))
    val post = viewModel.selectedPost.collectAsState(initial = null).value
    val photos = viewModel.photosForSelectedPost.collectAsState(initial = emptyList()).value
    LaunchedEffect(profileUserId) {
        if (!profileUserId.isNullOrBlank()) viewModel.loadProfile(profileUserId)
    }
    LaunchedEffect(postId) {
        viewModel.loadPostDetail(postId)
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Post detail") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                navigationIcon = {
                    Button(onClick = {
                        viewModel.clearPostDetail()
                        onBack()
                    }) {
                        Text("Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            ProfileBottomBar(
                currentPage = currentPage,
                onNavigateToHome = onNavigateToHome,
                onNavigateToChats = onNavigateToChats,
                onNavigateToMap = onNavigateToMap,
                onNavigateToStore = onNavigateToStore,
                onNavigateToProfile = onNavigateToProfile
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF1F5F9))
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = post?.caption?.takeIf { it.isNotBlank() } ?: "(No caption)",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E293B)
                    )
                    post?.let {
                        Text(
                            text = formatEpochMillis(it.createdAt),
                            color = Color.Gray,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
            if (photos.isEmpty()) {
                item {
                    Text(
                        text = "No photos for this post.",
                        color = Color.Gray,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(photos, key = { it.id }) { photo ->
                    BackendPhoto(
                        source = photo.thumbnailUrl ?: photo.url,
                        contentDescription = "Post photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileUsersListScaffold(
    title: String,
    users: List<com.yourapp.model.User>,
    currentPage: Int,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToChats: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToStore: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                navigationIcon = {
                    Button(onClick = onBack) { Text("Back") }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            ProfileBottomBar(
                currentPage = currentPage,
                onNavigateToHome = onNavigateToHome,
                onNavigateToChats = onNavigateToChats,
                onNavigateToMap = onNavigateToMap,
                onNavigateToStore = onNavigateToStore,
                onNavigateToProfile = onNavigateToProfile
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF1F5F9))
        ) {
            if (users.isEmpty()) {
                item {
                    Text(
                        text = "No users yet.",
                        color = Color.Gray,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            } else {
                items(users, key = { it.id.toString() }) { user ->
                    val displayName = user.displayName ?: user.email.substringBefore("@")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenUserProfile(user.id.toString()) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE2E8F0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = displayName.firstOrNull()?.uppercase() ?: "?",
                                color = Color(0xFF334155),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = displayName,
                            color = Color(0xFF1E293B)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileBottomBar(
    currentPage: Int,
    onNavigateToHome: () -> Unit,
    onNavigateToChats: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToStore: () -> Unit,
    onNavigateToProfile: () -> Unit
) {
    BottomAppBar(containerColor = Color.White) {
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
            IconButton(onClick = onNavigateToChats) {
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

private fun formatEpochMillis(epochMillis: Long): String {
    val formatter = SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault())
    return formatter.format(Date(epochMillis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddPostSheet(
    onDismiss: () -> Unit,
    onSubmit: (caption: String, selectedImageUri: Uri) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var caption by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        selectedImageUri = uri
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Create post",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = Color(0xFF1E293B)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { pickImageLauncher.launch("image/*") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (selectedImageUri == null) "Select photo" else "Change photo")
            }
            selectedImageUri?.let { uri ->
                Spacer(modifier = Modifier.height(8.dp))
                BackendPhoto(
                    source = uri.toString(),
                    contentDescription = "Selected post photo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Caption") },
                placeholder = { Text("Write a caption...") }
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = {
                    selectedImageUri?.let { uri ->
                        onSubmit(caption.trim(), uri)
                    }
                },
                enabled = selectedImageUri != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Post")
            }
        }
    }
}

@Composable
private fun BackendPhoto(
    source: String?,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmapState = produceState<Bitmap?>(initialValue = null, source) {
        value = withContext(Dispatchers.IO) { loadBitmapFromSource(context, source) }
    }

    if (bitmapState.value != null) {
        Image(
            bitmap = bitmapState.value!!.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = modifier.background(Color(0xFFE2E8F0)),
            contentAlignment = Alignment.Center
        ) {
            Text("No post photo", color = Color(0xFF64748B), fontSize = 12.sp)
        }
    }
}

private fun loadBitmapFromSource(context: Context, source: String?): Bitmap? {
    if (source.isNullOrBlank()) return null
    return try {
        when {
            source.startsWith("content://") -> {
                context.contentResolver.openInputStream(Uri.parse(source))?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }
            source.startsWith("http://") || source.startsWith("https://") || source.startsWith("file://") -> {
                URL(source).openStream().use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }
            else -> BitmapFactory.decodeFile(source)
        }
    } catch (_: Exception) {
        null
    }
}

private suspend fun uploadPhotoToFirebaseStorage(
    context: Context,
    sourceUri: Uri,
    userId: String
): String? {
    return withContext(Dispatchers.IO) {
        tryUploadPhotoToFirebaseStorage(context, sourceUri, userId)
    }
}

private fun tryUploadPhotoToFirebaseStorage(
    context: Context,
    sourceUri: Uri,
    userId: String
): String? {
    return try {
        val app = FirebaseApp.initializeApp(context) ?: return null
        val storage = FirebaseStorage.getInstance(app)
        val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() } ?: return null
        val remotePath = "profile_posts/$userId/post_${System.currentTimeMillis()}.jpg"
        val fileRef = storage.reference.child(remotePath)
        Tasks.await(fileRef.putBytes(bytes))
        Tasks.await(fileRef.downloadUrl).toString()
    } catch (_: Exception) {
        null
    }
}
