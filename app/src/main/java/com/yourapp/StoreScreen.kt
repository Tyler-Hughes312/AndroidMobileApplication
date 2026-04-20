package com.yourapp

import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yourapp.model.Friend
import com.yourapp.model.PayoutStatuses
import com.yourapp.model.TicketTypes
import com.yourapp.model.Ticket
import com.yourapp.model.TicketListing
import com.yourapp.model.VerificationStatuses
import com.yourapp.payment.StripePaymentService
import com.yourapp.viewmodel.TicketViewModel
import com.yourapp.viewmodel.TicketViewModelFactory
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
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
    val app = LocalContext.current.applicationContext as Application
    val viewModel: TicketViewModel = viewModel(factory = TicketViewModelFactory(app))
    val activeListings by viewModel.activeListings.collectAsState(initial = emptyList())
    val myListings by viewModel.myListings.collectAsState(initial = emptyList())
    val myPurchases by viewModel.myPurchases.collectAsState(initial = emptyList())
    val marketAveragePrice by viewModel.marketAveragePrice.collectAsState(initial = 0.0)
    val appData = LocalAppData.current
    val isReviewer = appData.currentUser?.userType == "admin"

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val paymentService = remember { StripePaymentService() }
    var showPostSheet by remember { mutableStateOf(false) }
    var rejectNotes by remember { mutableStateOf("") }

    LaunchedEffect(currentUserId, ticketListings) {
        viewModel.refreshAll(currentUserId)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Marketplace", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                actions = {
                    TextButton(
                        onClick = {
                            if (currentUserId.isNullOrBlank()) {
                                scope.launch { snackbarHostState.showSnackbar("Sign in to post tickets.") }
                            } else {
                                showPostSheet = true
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
            BottomAppBar(containerColor = Color.White) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onNavigateToHome) {
                        Icon(Icons.Filled.Home, "Home", tint = if (currentPage == 0) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToChats) {
                        Icon(Icons.Filled.Email, "Chats", tint = if (currentPage == 1) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToMap) {
                        Icon(Icons.Filled.Place, "Map", tint = if (currentPage == 2) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToStore) {
                        Icon(Icons.Filled.ShoppingCart, "Store", tint = if (currentPage == 3) Color(0xFF7C3AED) else Color.Gray)
                    }
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Filled.Person, "Profile", tint = if (currentPage == 4) Color(0xFF7C3AED) else Color.Gray)
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF8FAFC))
        ) {
            if (!currentUserId.isNullOrBlank()) {
                Button(
                    onClick = { showPostSheet = true },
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
                                    val intent = withContext(Dispatchers.IO) {
                                        paymentService.createPaymentIntent(
                                            listingId = listing.id,
                                            buyerUserId = currentUserId,
                                            amountDollars = listing.price
                                        )
                                    }
                                    viewModel.markPaidHeld(
                                        listing.id,
                                        currentUserId,
                                        intent.paymentIntentId,
                                        chargeId = null
                                    )
                                    snackbarHostState.showSnackbar("Payment authorized and held. Await ticket confirmation.")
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

    if (showPostSheet && !currentUserId.isNullOrBlank()) {
        PostTicketSheet(
            onDismiss = { showPostSheet = false },
            onSubmit = { eventName, venue, price, qty, proofUri ->
                viewModel.postMobileQrListing(
                    sellerId = currentUserId,
                    eventName = eventName,
                    venue = venue,
                    price = price,
                    qtyAvailable = qty,
                    proofUrl = proofUri
                )
                showPostSheet = false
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostTicketSheet(
    onDismiss: () -> Unit,
    onSubmit: (eventName: String, venue: String, price: Double, qty: Int, proofUri: String) -> Unit
) {
    var eventName by remember { mutableStateOf("") }
    var venue by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    var proofUri by remember { mutableStateOf<Uri?>(null) }
    val proofLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        proofUri = uri
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Post Mobile QR Ticket", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("Ticket type: ${TicketTypes.MOBILE_QR}", color = Color(0xFF64748B), fontSize = 12.sp)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = eventName, onValueChange = { eventName = it }, label = { Text("Event Name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = venue, onValueChange = { venue = it }, label = { Text("Venue") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text("Price") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("Quantity") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            Button(onClick = { proofLauncher.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                Text(if (proofUri == null) "Upload Ticket Proof" else "Proof Selected")
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    val parsedPrice = price.toDoubleOrNull() ?: return@Button
                    val parsedQty = qty.toIntOrNull() ?: return@Button
                    val proof = proofUri?.toString() ?: return@Button
                    if (eventName.isBlank() || venue.isBlank()) return@Button
                    onSubmit(eventName.trim(), venue.trim(), parsedPrice, parsedQty, proof)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = proofUri != null
            ) {
                Text("Submit for Verification")
            }
        }
    }
}
