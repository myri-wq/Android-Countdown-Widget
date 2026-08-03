package com.countdown.widget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import com.countdown.widget.ui.CountdownViewModel
import com.countdown.widget.ui.MainScreen

/** Host activity for the in-app Compose UI. */
class MainActivity : ComponentActivity() {

    private val viewModel: CountdownViewModel by viewModels {
        CountdownViewModel.factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                MainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The date may have rolled over while the app was backgrounded; the day
        // counts are derived, so a recompute is all that is needed.
        viewModel.refresh()
    }
}
