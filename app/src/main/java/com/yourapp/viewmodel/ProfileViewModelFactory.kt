package com.yourapp.viewmodel

// -------- AI usage (prompts) --------
// Prompt: "Agent 4 - create ProfileViewModelFactory(application) and wire user/profilePost/friendship/photo repositories from NightlifeApplication."

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.yourapp.database.NightlifeApplication

class ProfileViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val nightlifeApplication = application as? NightlifeApplication
            ?: throw IllegalArgumentException("Application must be NightlifeApplication")
        // This factory wires repositories needed by the profile screen ViewModel.
        return ProfileViewModel(
            nightlifeApplication.userRepository,
            nightlifeApplication.profilePostRepository,
            nightlifeApplication.friendshipRepository,
            nightlifeApplication.photoRepository
        ) as T
    }
}
