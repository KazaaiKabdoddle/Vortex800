package com.vortex800.dash

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.vortex800.dash.alerts.ThresholdAlertManager
import com.vortex800.dash.repository.ObdRepository
import com.vortex800.dash.ui.Vortex800App

class MainActivity : ComponentActivity() {
    private lateinit var repository: ObdRepository
    private lateinit var thresholdAlertManager: ThresholdAlertManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Draw behind system bars; Compose applies safe-drawing insets to keep controls clear.
        WindowCompat.enableEdgeToEdge(window)
        repository = ObdRepository(applicationContext)
        thresholdAlertManager = ThresholdAlertManager(applicationContext)
        setContent { Vortex800App(repository, thresholdAlertManager) }
    }

    override fun onDestroy() {
        if (::thresholdAlertManager.isInitialized) thresholdAlertManager.close()
        if (::repository.isInitialized) repository.close()
        super.onDestroy()
    }
}
