package com.yourapp

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import com.yourapp.model.Friend
import com.yourapp.model.PayoutStatuses
import com.yourapp.model.Ticket
import com.yourapp.model.TicketListing
import com.yourapp.model.TicketTypes
import com.yourapp.model.VerificationStatuses
import com.yourapp.payment.SquarePaymentService
import com.yourapp.ui.theme.NightLifeStyle
import com.yourapp.viewmodel.TicketViewModel
import com.yourapp.viewmodel.TicketViewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NightLifeStoreScreen(
    currentUserId: String?,
    ticketListings: List<TicketListing>,
    myTickets: List<Ticket>,
    mockFriends: List<Friend>,
    currentPage: Int = 3,
    onNavigateToHome: () -> Unit = {},
    onNavigateToChats: () -> Unit = {},
    onNavigateToMap: () -> Unit = {},
    onNavigateToStore: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val androidApplication = LocalContext.current.applicationContext as Application
    val viewModel: TicketViewModel = viewModel(factory = TicketViewModelFactory(androidApplication))
    val activeListings by viewModel.activeListings.collectAsState(initial = emptyList())
    val myListings by viewModel.myListings.collectAsState(initial = emptyList())
    val myPurchases by viewModel.myPurchases.collectAsState(initial = emptyList())
    val marketAveragePrice by viewModel.marketAveragePrice.collectAsState(initial = 0.0)
    val appData = LocalAppData.current
    val isReviewer = appData.currentUser?.userType == "admin"

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val paymentService = remember { SquarePaymentService() }
    var showPostPage by remember { mutableStateOf(false) }
    var rejectNotes by remember { mutableStateOf("") }

    LaunchedEffect(currentUserId, ticketListings) {
        viewModel.refreshAll(currentUserId)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Marketplace", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NightLifeStyle.Surface),
                actions = {
                    TextButton(
                        onClick = {
                            if (currentUserId.isNullOrBlank()) {
                                scope.launch { snackbarHostState.showSnackbar("Sign in to post tickets.") }
                            } else {
                                showPostPage = true
                            }
                        }
                    ) {
                        Text("Post Ticket")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            BottomAppBar(containerColor = NightLifeStyle.Surface) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateToHome) {
                        Icon(Icons.Filled.Home, "Home", tint = if (currentPage == 0) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToChats) {
                        Icon(Icons.Filled.Email, "Chats", tint = if (currentPage == 1) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(Icons.Filled.Place, "Map", tint = if (currentPage == 2) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToStore) {
                        Icon(Icons.Filled.ShoppingCart, "Store", tint = if (currentPage == 3) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Filled.Person, "Profile", tint = if (currentPage == 4) NightLifeStyle.Accent else NightLifeStyle.NavInactive)
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NightLifeStyle.ScreenBackground)
        ) {
            if (!currentUserId.isNullOrBlank()) {
                Button(
                    onClick = { showPostPage = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Post Ticket")
                }
            }

            Text(
                text = "Available Tickets",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(16.dp),
                color = Color(0xFF1E293B)
            )
            if (activeListings.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Marketplace Average", fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                        Text(
                            "$${String.format("%.2f", marketAveragePrice)} average ticket",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7C3AED)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (myListings.isNotEmpty() && !currentUserId.isNullOrBlank()) {
                val escrowHeldTotal = myListings
                    .filter { it.payoutStatus == PayoutStatuses.HELD || it.payoutStatus == PayoutStatuses.RELEASING }
                    .sumOf { it.price * it.qtyAvailable }
                val escrowReleasedTotal = myListings
                    .filter { it.payoutStatus == PayoutStatuses.RELEASED }
                    .sumOf { it.price * it.qtyAvailable }
                Text(
                    text = "My Listings",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = Color(0xFF334155)
                )
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Escrow Funds", fontWeight = FontWeight.SemiBold, color = Color(0xFF334155))
                        Text(
                            "Held: $${String.format("%.2f", escrowHeldTotal)}",
                            color = Color(0xFF7C3AED),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Released: $${String.format("%.2f", escrowReleasedTotal)}",
                            color = Color(0xFF0F766E),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(myListings) { listing ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(listing.eventName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Verification: ${listing.verificationStatus}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    "Payout: ${listing.payoutStatus}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (myPurchases.isNotEmpty() && !currentUserId.isNullOrBlank()) {
                Text(
                    text = "My Purchases",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = Color(0xFF334155)
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 220.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(myPurchases) { listing ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(listing.eventName, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Payment: ${listing.paymentStatus}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                if (listing.payoutStatus == PayoutStatuses.HELD && listing.buyerConfirmedAt == null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(onClick = { viewModel.confirmReceived(listing.id, currentUserId) }) {
                                        Text("Confirm Received Ticket")
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (myTickets.isNotEmpty() && !currentUserId.isNullOrBlank()) {
                Text(
                    text = "My Tickets",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = Color(0xFF334155)
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 180.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(myTickets) { ticket ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ticket.eventName ?: "Event ticket",
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF1E293B)
                                    )
                                    Text(
                                        text = ticket.venue ?: "Unknown venue",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                Text(
                                    text = "x${ticket.qty}",
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7C3AED)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (isReviewer) {
                val pending = myListings.filter { it.verificationStatus == VerificationStatuses.PENDING_REVIEW } +
                    activeListings.filter { it.verificationStatus == VerificationStatuses.PENDING_REVIEW }
                if (pending.isNotEmpty()) {
                    Text(
                        text = "Pending Review",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = Color(0xFF334155)
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 220.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(pending.distinctBy { it.id }) { listing ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(listing.eventName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        listing.verificationProofUrl ?: "No proof URL",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            viewModel.approveListing(
                                                listing.id,
                                                appData.currentUser?.id?.toString() ?: "reviewer",
                                                currentUserId
                                            )
                                        }) { Text("Approve") }
                                        Button(onClick = {
                                            val notes = rejectNotes.ifBlank { "Rejected by reviewer" }
                                            viewModel.rejectListing(
                                                listing.id,
                                                appData.currentUser?.id?.toString() ?: "reviewer",
                                                notes,
                                                currentUserId
                                            )
                                            rejectNotes = ""
                                        }) { Text("Reject") }
                                    }
                                    OutlinedTextField(
                                        value = rejectNotes,
                                        onValueChange = { rejectNotes = it },
                                        label = { Text("Rejection note") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeListings.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No tickets available right now.", color = Color.Gray)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(activeListings) { listing ->
                        TicketListingCard(listing) {
                            scope.launch {
                                if (currentUserId.isNullOrBlank()) {
                                    snackbarHostState.showSnackbar("Sign in to buy tickets.")
                                    return@launch
                                }
                                runCatching {
                                    val payment = withContext(Dispatchers.IO) {
                                        paymentService.authorizeBuyerPayment(
                                            listingId = listing.id,
                                            buyerUserId = currentUserId,
                                            amountDollars = listing.price
                                        )
                                    }
                                    viewModel.markPaidHeld(
                                        listing.id,
                                        currentUserId,
                                        payment.paymentId,
                                        chargeId = null
                                    )
                                    snackbarHostState.showSnackbar("Square payment ${payment.status}. Funds held in escrow.")
                                }.onFailure {
                                    snackbarHostState.showSnackbar("Payment failed: ${it.message ?: "unknown error"}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPostPage && !currentUserId.isNullOrBlank()) {
        PostTicketListingPage(
            sellerUserId = currentUserId,
            onBack = { showPostPage = false },
            onSubmit = { eventName, venue, price, qty, proofUri ->
                viewModel.postMobileQrListing(
                    sellerId = currentUserId,
                    eventName = eventName,
                    venue = venue,
                    price = price,
                    qtyAvailable = qty,
                    proofUrl = proofUri
                )
                showPostPage = false
            }
        )
    }
}

@Composable
fun TicketListingCard(listing: TicketListing, onBuyClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listing.eventName,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                Text(
                    text = listing.venue ?: "Unknown Venue",
                    fontSize = 14.sp,
                    color = Color(0xFF64748B)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${listing.qtyAvailable} left",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF7C3AED)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$${String.format("%.2f", listing.price)}",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onBuyClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Buy", fontSize = 14.sp)
                }
            }
        }
    }
}

private enum class ListingStep(val title: String) {
    EVENT("Event"),
    TICKET("Ticket"),
    DELIVERY("Delivery"),
    PAYMENT("Payment"),
    REVIEW("Review")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostTicketListingPage(
    sellerUserId: String,
    onBack: () -> Unit,
    onSubmit: (eventName: String, venue: String, price: Double, qty: Int, proofUri: String) -> Unit
) {
    var eventName by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    var ticketSection by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    var receiverMethod by remember { mutableStateOf("Mobile transfer") }
    var sellerSquareEmail by remember { mutableStateOf("") }
    var sellerSquareAccountId by remember { mutableStateOf("") }
    var squareOnboardingUrl by remember { mutableStateOf("") }
    var squareStatusText by remember { mutableStateOf("") }
    var isConnectingSquare by remember { mutableStateOf(false) }
    var currentStep by remember { mutableStateOf(ListingStep.EVENT) }
    var proofUri by remember { mutableStateOf<Uri?>(null) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val squarePaymentService = remember { SquarePaymentService() }
    val proofLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        proofUri = uri
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create Listing", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onBack) { Text("Cancel") }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text("Sell your ticket", fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Color(0xFF1E293B))
            Text(
                "Ticketmaster-style listing flow with delivery and payout details.",
                color = Color(0xFF64748B),
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Step ${currentStep.ordinal + 1} of ${ListingStep.entries.size}: ${currentStep.title}",
                color = Color(0xFF475569),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(12.dp))
            if (currentStep == ListingStep.EVENT) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Event details", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = eventName,
                            onValueChange = { eventName = it },
                            label = { Text("Event name") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = venue,
                            onValueChange = { venue = it },
                            label = { Text("Venue") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = ticketSection,
                            onValueChange = { ticketSection = it },
                            label = { Text("Section / row / notes (optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            if (currentStep == ListingStep.TICKET) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Ticket & price", fontWeight = FontWeight.SemiBold)
                        Text("Ticket type: ${TicketTypes.MOBILE_QR}", color = Color(0xFF64748B), fontSize = 12.sp)
                        OutlinedTextField(
                            value = price,
                            onValueChange = { price = it },
                            label = { Text("Price (USD)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = qty,
                            onValueChange = { qty = it },
                            label = { Text("Quantity") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            if (currentStep == ListingStep.DELIVERY) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Receiver method", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = receiverMethod,
                            onValueChange = { receiverMethod = it },
                            label = { Text("Transfer method for buyer") },
                            supportingText = { Text("Example: Ticketmaster transfer, QR handoff, email transfer") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                proofLauncher.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (proofUri == null) "Upload Ticket Proof" else "Proof Selected")
                        }
                    }
                }
            }
            if (currentStep == ListingStep.PAYMENT) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Square seller setup", fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A))
                        OutlinedTextField(
                            value = sellerSquareEmail,
                            onValueChange = { sellerSquareEmail = it },
                            label = { Text("Seller payout email") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    isConnectingSquare = true
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            squarePaymentService.createSellerOnboardingLink(
                                                sellerUserId = sellerUserId,
                                                sellerEmail = sellerSquareEmail.trim()
                                            )
                                        }
                                    }.onSuccess { result ->
                                        sellerSquareAccountId = result.sellerAccountId
                                        squareOnboardingUrl = result.onboardingUrl
                                        squareStatusText = "Square account linked: ${result.status}"
                                    }.onFailure {
                                        squareStatusText = "Could not connect Square: ${it.message ?: "unknown error"}"
                                    }
                                    isConnectingSquare = false
                                }
                            },
                            enabled = sellerSquareEmail.isNotBlank() && !isConnectingSquare,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isConnectingSquare) "Connecting Square..." else "Connect Square account")
                        }
                        if (squareStatusText.isNotBlank()) {
                            Text(squareStatusText, color = Color(0xFF475569), fontSize = 12.sp)
                        }
                        if (squareOnboardingUrl.isNotBlank()) {
                            Text("Onboarding link: $squareOnboardingUrl", color = Color(0xFF1D4ED8), fontSize = 12.sp)
                        }
                    }
                }
            }
            if (currentStep == ListingStep.REVIEW) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Review listing", fontWeight = FontWeight.SemiBold)
                        Text("Event: $eventName")
                        Text("Venue: $venue")
                        Text("Price: $price")
                        Text("Quantity: $qty")
                        Text("Receiver method: $receiverMethod")
                        Text(
                            if (sellerSquareAccountId.isBlank()) "Square account: not connected" else "Square account: $sellerSquareAccountId",
                            color = if (sellerSquareAccountId.isBlank()) Color(0xFFB91C1C) else Color(0xFF0F766E)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        currentStep = ListingStep.entries[(currentStep.ordinal - 1).coerceAtLeast(0)]
                    },
                    enabled = currentStep != ListingStep.EVENT,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Back")
                }
                if (currentStep != ListingStep.REVIEW) {
                    Button(
                        onClick = {
                            currentStep = ListingStep.entries[(currentStep.ordinal + 1).coerceAtMost(ListingStep.entries.lastIndex)]
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Next")
                    }
                } else {
                    Button(
                        onClick = {
                            val parsedPrice = price.toDoubleOrNull() ?: return@Button
                            val parsedQty = qty.toIntOrNull() ?: return@Button
                            val proof = proofUri?.toString() ?: return@Button
                            if (!isPostTicketListingReady(
                                    eventName = eventName,
                                    venue = venue,
                                    price = price,
                                    qty = qty,
                                    receiverMethod = receiverMethod,
                                    proofSelected = proofUri != null,
                                    squareSellerAccountId = sellerSquareAccountId
                                )
                            ) return@Button
                            onSubmit(eventName.trim(), venue.trim(), parsedPrice, parsedQty, proof)
                        },
                        modifier = Modifier.weight(1f),
                        enabled = isPostTicketListingReady(
                            eventName = eventName,
                            venue = venue,
                            price = price,
                            qty = qty,
                            receiverMethod = receiverMethod,
                            proofSelected = proofUri != null,
                            squareSellerAccountId = sellerSquareAccountId
                        )
                    ) {
                        Text("Submit listing")
                    }
                }
            }
        }
    }
}

internal fun isPostTicketListingReady(
    eventName: String,
    venue: String,
    price: String,
    qty: String,
    receiverMethod: String,
    proofSelected: Boolean,
    squareSellerAccountId: String
): Boolean {
    val parsedPrice = price.toDoubleOrNull()
    val parsedQty = qty.toIntOrNull()
    return eventName.isNotBlank() &&
        venue.isNotBlank() &&
        receiverMethod.isNotBlank() &&
        proofSelected &&
        squareSellerAccountId.isNotBlank() &&
        parsedPrice != null &&
        parsedPrice > 0.0 &&
        parsedQty != null &&
        parsedQty > 0
}
