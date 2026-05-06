package com.yourapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yourapp.database.NightlifeApplication
import com.yourapp.model.Photo
import com.yourapp.model.Venue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import com.yourapp.ui.theme.NightLifeStyle
import java.net.URL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarDetailsBottomSheet(
    venue: Venue,
    onDismiss: () -> Unit,
    onOpenTickets: () -> Unit,
    onCheckIn: (Venue) -> Unit,
    onCheckOut: (Venue) -> Unit,
    refreshKey: Int = 0
) {
    val context = LocalContext.current
    val appData = LocalAppData.current
    val nightlifeApplication = context.applicationContext as? NightlifeApplication
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val goingUserIds by produceState(initialValue = emptyList<String>(), venue.id, refreshKey) {
        value = withContext(Dispatchers.IO) {
            val currentVenueGoings = nightlifeApplication?.goingRepository?.getCurrentNightByVenueId(venue.id).orEmpty()
            currentVenueGoings.map { it.userId }
        }
    }

    val venuePhotos by produceState(initialValue = emptyList<Photo>(), venue.id) {
        value = withContext(Dispatchers.IO) {
            val venuePhotoLinks = nightlifeApplication?.venuePhotoRepository?.getByVenueId(venue.id).orEmpty()
            venuePhotoLinks.mapNotNull { photoLink -> nightlifeApplication?.photoRepository?.getById(photoLink.photoId) }
        }
    }
    val taggedPosts by produceState(
        initialValue = emptyList<com.yourapp.repository.ProfilePostWithCover>(),
        venue.id
    ) {
        value = withContext(Dispatchers.IO) {
            nightlifeApplication?.profilePostRepository?.getPostsWithCoverByTaggedVenueId(venue.id).orEmpty()
        }
    }

    val matchingTickets = matchingTicketListingsForVenue(appData.ticketListings, venue.name)
    val friendsGoing = friendNamesGoingToVenue(goingUserIds = goingUserIds, friends = appData.friends)
    val venueTaggedPosts = matchingTaggedPostsForVenue(taggedPosts, venue.id, venue.name)
    val currentUserId = appData.currentUser?.id?.toString()
    val alreadyCheckedIn = !currentUserId.isNullOrBlank() && goingUserIds.contains(currentUserId)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NightLifeStyle.Surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = venue.name, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = NightLifeStyle.TextPrimary)
                    Text(
                        text = "${venue.type} - ${venue.address ?: stringResource(R.string.bar_details_address_unavailable)}",
                        color = NightLifeStyle.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = NightLifeStyle.TextPrimary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatChip(label = stringResource(R.string.bar_details_total_going), value = goingUserIds.distinct().size.toString())
                StatChip(label = stringResource(R.string.bar_details_friends_going), value = friendsGoing.size.toString())
                StatChip(
                    label = stringResource(R.string.bar_details_google_rating),
                    value = venue.rating?.let { String.format("%.1f", it) }
                        ?: stringResource(R.string.bar_details_rating_not_available)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.bar_details_friends_going), style = MaterialTheme.typography.titleMedium, color = NightLifeStyle.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
            if (friendsGoing.isEmpty()) {
                Text(stringResource(R.string.bar_details_no_friends_going), color = NightLifeStyle.TextSecondary, fontSize = 13.sp)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(friendsGoing) { name ->
                        Box(
                            modifier = Modifier
                                .background(NightLifeStyle.MutedSurface, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(name, color = NightLifeStyle.CyanSoft, fontSize = 13.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.bar_details_photos_title), style = MaterialTheme.typography.titleMedium, color = NightLifeStyle.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
            if (venuePhotos.isEmpty()) {
                Text(stringResource(R.string.bar_details_no_photos), color = NightLifeStyle.TextSecondary, fontSize = 13.sp)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(venuePhotos, key = { it.id }) { photo ->
                        VenuePhotoPreview(
                            source = photo.thumbnailUrl ?: photo.url,
                            modifier = Modifier
                                .size(width = 140.dp, height = 100.dp)
                                .background(NightLifeStyle.MutedSurface, RoundedCornerShape(10.dp))
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.bar_details_tagged_posts_title), style = MaterialTheme.typography.titleMedium, color = NightLifeStyle.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
            if (venueTaggedPosts.isEmpty()) {
                Text(stringResource(R.string.bar_details_no_tagged_posts), color = NightLifeStyle.TextSecondary, fontSize = 13.sp)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(venueTaggedPosts, key = { it.post.id }) { taggedPost ->
                        Column(modifier = Modifier.size(width = 160.dp, height = 160.dp)) {
                            VenuePhotoPreview(
                                source = taggedPost.coverPhotoUrl,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .background(NightLifeStyle.MutedSurface, RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = taggedPost.post.caption?.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.bar_details_tagged_at_format, venue.name),
                                fontSize = 12.sp,
                                color = NightLifeStyle.TextSecondary,
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.bar_details_rating_title), style = MaterialTheme.typography.titleMedium, color = NightLifeStyle.TextPrimary)
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.bar_details_google_places),
                        fontWeight = FontWeight.SemiBold,
                        color = NightLifeStyle.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = venue.rating?.let {
                            stringResource(R.string.bar_details_google_rating_value_format, it)
                        } ?: stringResource(R.string.bar_details_no_google_rating),
                        color = NightLifeStyle.TextSecondary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = stringResource(R.string.bar_details_ratings_count_format, venue.userRatingCount ?: 0),
                        color = NightLifeStyle.TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            if (matchingTickets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onOpenTickets,
                    colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.Accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.bar_details_view_tickets, matchingTickets.size))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            if (alreadyCheckedIn) {
                Button(
                    onClick = { onCheckOut(venue) },
                    colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.AccentDeep),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.bar_details_check_out))
                }
            } else {
                Button(
                    onClick = { onCheckIn(venue) },
                    colors = ButtonDefaults.buttonColors(containerColor = NightLifeStyle.Accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.bar_details_check_in))
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = NightLifeStyle.ElevatedSurface)) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(value, fontWeight = FontWeight.Bold, color = NightLifeStyle.TextPrimary)
            Text(label, color = NightLifeStyle.TextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun VenuePhotoPreview(
    source: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bitmapState = produceState<Bitmap?>(initialValue = null, source) {
        value = withContext(Dispatchers.IO) { loadBitmapFromSource(context, source) }
    }
    val bitmap = bitmapState.value
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.bar_details_venue_photo_content_description),
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.bar_details_no_photo), color = NightLifeStyle.TextSecondary, fontSize = 12.sp)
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
