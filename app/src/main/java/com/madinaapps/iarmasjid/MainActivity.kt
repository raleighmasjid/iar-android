package com.madinaapps.iarmasjid

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.madinaapps.iarmasjid.navigation.AppDestination
import com.madinaapps.iarmasjid.navigation.Navigation
import com.madinaapps.iarmasjid.ui.theme.IARTheme
import com.madinaapps.iarmasjid.utils.DayChangedBroadcastReceiver
import com.madinaapps.iarmasjid.utils.NotificationController
import com.madinaapps.iarmasjid.utils.NotificationLinkHandler
import com.madinaapps.iarmasjid.utils.RefreshNotificationsWorker
import com.madinaapps.iarmasjid.utils.canAskForNotifications
import com.madinaapps.iarmasjid.viewModel.NewsViewModel
import com.madinaapps.iarmasjid.viewModel.PrayerScreenViewModel
import com.madinaapps.iarmasjid.viewModel.QiblaViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val prayerScreenViewModel: PrayerScreenViewModel by viewModels()
    private val newsViewModel: NewsViewModel by viewModels()
    private val qiblaViewModel: QiblaViewModel by viewModels()
    private var pendingWebDestination by mutableStateOf<AppDestination.Web?>(null)
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        installSplashScreen()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.Transparent.hashCode()))

        NotificationController.setupNotificationChannels(applicationContext)

        if (savedInstanceState == null) {
            pendingWebDestination = NotificationLinkHandler.extractLink(intent)
            // Once the user has declined, only turning on a prayer alert asks again
            if (pendingWebDestination == null && canAskForNotifications()) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            IARTheme {
                Navigation(
                    prayerScreenViewModel = prayerScreenViewModel,
                    newsViewModel = newsViewModel,
                    qiblaViewModel = qiblaViewModel,
                    pendingWebDestination = pendingWebDestination,
                    onWebDestinationConsumed = { pendingWebDestination = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotificationLinkHandler.extractLink(intent)?.let { pendingWebDestination = it }
    }

    override fun onResume() {
        super.onResume()
        RefreshNotificationsWorker.schedulePeriodic(applicationContext)
        prayerScreenViewModel.loadData()
        prayerScreenViewModel.didResume = true

        newsViewModel.loadData(forceRefresh = false)

        ContextCompat.registerReceiver(
            this,
            dayChangedBroadcastReceiver,
            DayChangedBroadcastReceiver.getIntentFilter(),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onPause() {
        super.onPause()
        this.unregisterReceiver(dayChangedBroadcastReceiver)
    }

    private val dayChangedBroadcastReceiver = object : DayChangedBroadcastReceiver() {

        override fun onDayChanged() {
            prayerScreenViewModel.loadData()
            newsViewModel.loadData(forceRefresh = false)
        }
    }
}

