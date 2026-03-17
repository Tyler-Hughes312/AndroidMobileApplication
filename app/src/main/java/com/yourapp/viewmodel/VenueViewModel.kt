package com.yourapp.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourapp.model.Venue
import com.yourapp.repository.VenueRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VenueViewModel(private val repository: VenueRepository) : ViewModel() {

    // Expose a StateFlow of venues to the UI.
    // This will always hold the latest list from the database.
    val venues: StateFlow<List<Venue>> = repository.allVenues
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000), // Stay active for 5s after UI stops listening
            initialValue = emptyList()
        )

    /**
     * Called by the UI when the user's location is known or changes.
     * This triggers a network fetch and updates the local database.
     * The UI will automatically update thanks to the venues StateFlow.
     */
    fun onLocationUpdated(latitude: Double, longitude: Double) {
        viewModelScope.launch {
            repository.fetchNearbyVenues(latitude, longitude)
        }
    }
}
