package com.vortex800.dash

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.vortex800.dash.alerts.ThresholdAlertManager
import com.vortex800.dash.repository.ObdRepository
import com.vortex800.dash.ui.Vortex800App

/**
 * Owns connection-facing objects for the lifetime of the Activity's ViewModelStore.
 * Configuration changes recreate MainActivity but retain this model, repository, and transport.
 */
class MainActivityModel(application: Application) : ViewModel() {
    val repository = ObdRepository(application.applicationContext)
    val thresholdAlertManager = ThresholdAlertManager(application.applicationContext)

    override fun onCleared() {
        thresholdAlertManager.close()
        repository.close()
        super.onCleared()
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MainActivityModel::class.java)) {
                return MainActivityModel(application) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}

class MainActivity : ComponentActivity() {
    private val activityModel: MainActivityModel by viewModels {
        MainActivityModel.Factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Draw behind system bars; Compose applies safe-drawing insets to keep controls clear.
        WindowCompat.enableEdgeToEdge(window)
        setContent {
            Vortex800App(activityModel.repository, activityModel.thresholdAlertManager)
        }
    }
}
