// view/UserFragment.kt
package com.yourapp.view

import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import android.os.Bundle
import android.view.View
import com.yourapp.R
import com.yourapp.viewmodel.UserViewModel

class UserFragment : Fragment(R.layout.fragment_user) {

    private val viewModel: UserViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        viewModel.user.observe(viewLifecycleOwner) { user ->
            // Update UI with user data
        }

        viewModel.fetchUser("some-user-id")
    }
}
