package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.service.FloatingWellbeingService
import com.example.service.SettingsUtils
import com.example.service.WellbeingJobService
import com.example.ui.MainAppScreen
import com.example.ui.OnboardingScreen
import com.example.ui.WellbeingViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    
    private val viewModel: WellbeingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val settings by viewModel.settingsState.collectAsState()
                    val context = LocalContext.current

                    // Start/Stop Wellbeing Service reactively based on user settings
                    LaunchedEffect(settings.systemActive, settings.onboardingCompleted) {
                        val serviceIntent = Intent(context, FloatingWellbeingService::class.java)
                        if (settings.systemActive && settings.onboardingCompleted) {
                            try {
                                WellbeingJobService.schedulePeriodicKeepAlive(context)
                                context.startService(serviceIntent)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        } else {
                            try {
                                WellbeingJobService.cancelAll(context)
                                context.stopService(serviceIntent)
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }

                    if (!settings.onboardingCompleted) {
                        OnboardingScreen(
                            onFinish = {
                                viewModel.completeOnboarding()
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        MainAppScreen(
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}
