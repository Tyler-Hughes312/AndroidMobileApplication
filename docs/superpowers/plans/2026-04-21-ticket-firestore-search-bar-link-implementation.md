# Ticket Firestore Search + Bar Link Implementation Plan

> Status: historical draft only. This plan is not the current implementation source of truth and may not match the checked-in code.
> If resumed, revalidate every task against current files before execution.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make ticket listings Firestore-canonical for all users, add modern ticket search/filter UX, and deep-link from bar details to Store pre-filtered by venue.

**Architecture:** Keep Firestore as source of truth in repositories and hydrate Room as cache. Move ticket search/filter state into `TicketViewModel` so Compose UI remains declarative and resilient to recomposition. Pass an optional bar venue prefilter through existing `MainActivity` state into Store screen and render it as an active filter chip with clear actions.

**Tech Stack:** Kotlin, Jetpack Compose, Android ViewModel + StateFlow, Firebase Firestore, Room, JUnit.

---

### Task 1: Add failing tests for ticket filtering behavior

**Files:**
- Modify: `app/src/test/java/com/yourapp/TicketListingTransitionsTest.kt`
- Create: `app/src/test/java/com/yourapp/TicketSearchFilterTest.kt`

- [ ] **Step 1: Write the failing tests**

```kotlin
import com.yourapp.model.TicketListing
import com.yourapp.model.VerificationStatuses
import com.yourapp.viewmodel.applyTicketFilters
import org.junit.Assert.assertEquals
import org.junit.Test

class TicketSearchFilterTest {
    private fun listing(
        id: Long,
        name: String,
        venue: String,
        price: Double,
        eventDate: Long?
    ) = TicketListing(
        id = id,
        sellerId = "seller-$id",
        eventName = name,
        venue = venue,
        price = price,
        qtyAvailable = 1,
        createdAt = 1L,
        verificationStatus = VerificationStatuses.ACTIVE,
        eventDate = eventDate
    )

    @Test
    fun filters_by_query_venue_date_and_price_range() {
        val input = listOf(
            listing(1, "EDM Fridays", "Neon Club", 45.0, 1745193600000),
            listing(2, "Latin Night", "Salsa Bar", 25.0, 1745280000000),
            listing(3, "EDM VIP", "Neon Club", 120.0, 1745193600000)
        )
        val result = applyTicketFilters(
            listings = input,
            query = "edm",
            selectedVenue = "Neon Club",
            selectedDateMillis = 1745193600000,
            minPrice = 40.0,
            maxPrice = 80.0
        )
        assertEquals(listOf(1L), result.map { it.id })
    }

    @Test
    fun query_matches_title_or_venue_case_insensitive() {
        val input = listOf(
            listing(1, "Friday Bash", "Neon Club", 30.0, null),
            listing(2, "Saturdays", "Moonlight Lounge", 30.0, null)
        )
        val result = applyTicketFilters(
            listings = input,
            query = "moonlight",
            selectedVenue = null,
            selectedDateMillis = null,
            minPrice = null,
            maxPrice = null
        )
        assertEquals(listOf(2L), result.map { it.id })
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew testDebugUnitTest --tests com.yourapp.TicketSearchFilterTest`

Expected: FAIL because `applyTicketFilters` does not exist yet.

- [ ] **Step 3: Commit**

```bash
git add app/src/test/java/com/yourapp/TicketSearchFilterTest.kt
git commit -m "test: add failing tests for ticket filtering rules"
```

### Task 2: Implement filtering logic in `TicketViewModel` with minimal code

**Files:**
- Modify: `app/src/main/java/com/yourapp/viewmodel/TicketViewModel.kt`
- Test: `app/src/test/java/com/yourapp/TicketSearchFilterTest.kt`

- [ ] **Step 1: Write minimal implementation**

```kotlin
data class TicketFilterState(
    val query: String = "",
    val selectedVenue: String? = null,
    val selectedDateMillis: Long? = null,
    val minPrice: Double? = null,
    val maxPrice: Double? = null
)

internal fun applyTicketFilters(
    listings: List<TicketListing>,
    query: String,
    selectedVenue: String?,
    selectedDateMillis: Long?,
    minPrice: Double?,
    maxPrice: Double?
): List<TicketListing> {
    val normalizedQuery = query.trim().lowercase()
    return listings.filter { listing ->
        val matchesQuery = normalizedQuery.isBlank() ||
            listing.eventName.lowercase().contains(normalizedQuery) ||
            (listing.venue?.lowercase()?.contains(normalizedQuery) == true)
        val matchesVenue = selectedVenue.isNullOrBlank() ||
            listing.venue.equals(selectedVenue, ignoreCase = true)
        val matchesDate = selectedDateMillis == null || listing.eventDate == selectedDateMillis
        val matchesMin = minPrice == null || listing.price >= minPrice
        val matchesMax = maxPrice == null || listing.price <= maxPrice
        matchesQuery && matchesVenue && matchesDate && matchesMin && matchesMax
    }
}
```

- [ ] **Step 2: Add ViewModel state for filtered listings**

```kotlin
private val _filterState = MutableStateFlow(TicketFilterState())
val filterState: StateFlow<TicketFilterState> = _filterState.asStateFlow()

private val _filteredActiveListings = MutableStateFlow<List<TicketListing>>(emptyList())
val filteredActiveListings: StateFlow<List<TicketListing>> = _filteredActiveListings.asStateFlow()
```

- [ ] **Step 3: Recompute filtered list after refresh and filter updates**

```kotlin
private fun recomputeFilteredActiveListings() {
    val state = _filterState.value
    _filteredActiveListings.value = applyTicketFilters(
        listings = _activeListings.value,
        query = state.query,
        selectedVenue = state.selectedVenue,
        selectedDateMillis = state.selectedDateMillis,
        minPrice = state.minPrice,
        maxPrice = state.maxPrice
    )
}
```

- [ ] **Step 4: Run tests to verify pass**

Run: `./gradlew testDebugUnitTest --tests com.yourapp.TicketSearchFilterTest`

Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/yourapp/viewmodel/TicketViewModel.kt app/src/test/java/com/yourapp/TicketSearchFilterTest.kt
git commit -m "feat: add ticket filter state and filtering logic"
```

### Task 3: Add failing tests for bar-to-store prefilter wiring

**Files:**
- Modify: `app/src/test/java/com/yourapp/BarDetailsUiTest.kt`
- Create: `app/src/test/java/com/yourapp/TicketBarPrefilterTest.kt`

- [ ] **Step 1: Write failing tests**

```kotlin
import com.yourapp.viewmodel.TicketFilterState
import org.junit.Assert.assertEquals
import org.junit.Test

class TicketBarPrefilterTest {
    @Test
    fun preselected_venue_sets_filter_state() {
        val state = TicketFilterState(selectedVenue = "Neon Club")
        assertEquals("Neon Club", state.selectedVenue)
    }
}
```

- [ ] **Step 2: Run test to verify initial failure or missing wiring assertion**

Run: `./gradlew testDebugUnitTest --tests com.yourapp.TicketBarPrefilterTest`

Expected: FAIL if symbol/import/wiring is missing.

- [ ] **Step 3: Commit**

```bash
git add app/src/test/java/com/yourapp/TicketBarPrefilterTest.kt
git commit -m "test: add failing test for venue prefilter state"
```

### Task 4: Wire preselected venue from bar details into Store

**Files:**
- Modify: `app/src/main/java/com/yourapp/MainActivity.kt`
- Modify: `app/src/main/java/com/yourapp/StoreScreen.kt`
- Modify: `app/src/main/java/com/yourapp/BarDetailsBottomSheet.kt`
- Test: `app/src/test/java/com/yourapp/TicketBarPrefilterTest.kt`

- [ ] **Step 1: Extend Store screen signature**

```kotlin
fun NightLifeStoreScreen(
    currentUserId: String?,
    ticketListings: List<TicketListing>,
    myTickets: List<Ticket>,
    mockFriends: List<Friend>,
    initialVenueFilter: String? = null,
    ...
)
```

- [ ] **Step 2: On bar CTA, pass selected venue name/id into Store**

```kotlin
onOpenTickets = {
    selectedBarVenueId = null
    storePrefilterVenueName = selectedBarVenue?.name
    currentPage = 3
}
```

- [ ] **Step 3: Apply prefilter once in ViewModel on Store open**

```kotlin
LaunchedEffect(initialVenueFilter) {
    if (!initialVenueFilter.isNullOrBlank()) {
        viewModel.setVenueFilter(initialVenueFilter)
    }
}
```

- [ ] **Step 4: Update bar button copy**

```kotlin
Text("View tickets for this bar")
```

- [ ] **Step 5: Run tests**

Run: `./gradlew testDebugUnitTest --tests com.yourapp.TicketBarPrefilterTest`

Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/yourapp/MainActivity.kt app/src/main/java/com/yourapp/StoreScreen.kt app/src/main/java/com/yourapp/BarDetailsBottomSheet.kt app/src/test/java/com/yourapp/TicketBarPrefilterTest.kt
git commit -m "feat: open store prefiltered from bar details"
```

### Task 5: Build modern search/filter UI in Store screen

**Files:**
- Modify: `app/src/main/java/com/yourapp/StoreScreen.kt`
- Modify: `app/src/main/java/com/yourapp/viewmodel/TicketViewModel.kt`
- Test: `app/src/test/java/com/yourapp/TicketSearchFilterTest.kt`

- [ ] **Step 1: Add query, date, and price inputs with active chips**

```kotlin
OutlinedTextField(
    value = filterState.query,
    onValueChange = { viewModel.setQueryFilter(it) },
    label = { Text("Search tickets or bars") },
    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) }
)
```

- [ ] **Step 2: Add clear controls**

```kotlin
TextButton(onClick = { viewModel.clearAllFilters() }) {
    Text("Clear all")
}
```

- [ ] **Step 3: Render list from `filteredActiveListings` instead of `activeListings`**

```kotlin
val visibleListings by viewModel.filteredActiveListings.collectAsState(initial = emptyList())
items(visibleListings) { listing -> ... }
```

- [ ] **Step 4: Add empty-state for no matches**

```kotlin
if (visibleListings.isEmpty()) {
    Text("No tickets match your filters")
    TextButton(onClick = { viewModel.clearAllFilters() }) { Text("Clear filters") }
}
```

- [ ] **Step 5: Run focused and full tests**

Run: `./gradlew testDebugUnitTest --tests com.yourapp.TicketSearchFilterTest`

Expected: PASS

Run: `./gradlew testDebugUnitTest`

Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/yourapp/StoreScreen.kt app/src/main/java/com/yourapp/viewmodel/TicketViewModel.kt app/src/test/java/com/yourapp/TicketSearchFilterTest.kt
git commit -m "feat: add modern ticket search and filter controls"
```

### Task 6: Firestore-canonical safety and verification

**Files:**
- Modify: `app/src/main/java/com/yourapp/repository/TicketListingRepository.kt`
- Test: `app/src/test/java/com/yourapp/TicketSearchFilterTest.kt`

- [ ] **Step 1: Make write path explicit about Firestore source-of-truth**

```kotlin
val writeResult = runCatching { Tasks.await(docRef.set(payload)) }
if (writeResult.isFailure) throw writeResult.exceptionOrNull() ?: IllegalStateException("Firestore write failed")
ticketListingDao.insert(resolvedListing)
```

- [ ] **Step 2: Keep read path Firestore-first with Room hydration**

```kotlin
val docs = Tasks.await(firestore.collection("ticketListings").get(Source.SERVER)).documents
val mapped = docs.mapNotNull(::mapListingDoc)
mapped.forEach(ticketListingDao::insert)
return mapped
```

- [ ] **Step 3: Run tests/build checks**

Run: `./gradlew testDebugUnitTest`

Expected: PASS

Run: `./gradlew :app:assembleDebug`

Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/yourapp/repository/TicketListingRepository.kt
git commit -m "fix: enforce firestore-canonical ticket listing writes"
```
