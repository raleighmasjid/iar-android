package com.madinaapps.iarmasjid.composable.prayer

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionState
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.model.PrayerTime
import com.madinaapps.iarmasjid.model.json.PrayerDay
import com.madinaapps.iarmasjid.utils.NotificationController
import com.madinaapps.iarmasjid.viewModel.SettingsViewModel

@Composable
fun PrayerRowDivider() {
    HorizontalDivider(
        modifier = Modifier
            .padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outline,
        thickness = 0.5.dp
    )
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PrayerDayView(prayerDay: PrayerDay?, current: PrayerTime?, showTaraweeh: Boolean, viewModel: SettingsViewModel = hiltViewModel()) {
    val taraweehAlpha = if (prayerDay?.hasTaraweeh() == true) 1.0f else 0.8f

    var pendingNotification by remember { mutableStateOf<Prayer?>(null) }
    var showPermissionAlert by remember { mutableStateOf(false) }

    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()

    val notificationType by viewModel.notificationType.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val activity = LocalActivity.current

    // Covers both the Android 13+ permission and the switch in system settings on older versions
    var notificationsAllowed by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    // Each sound has its own channel, which can be turned off while other notifications stay on
    var blockedTypes by remember { mutableStateOf(NotificationController.blockedTypes(context)) }

    fun isChannelBlocked(prayer: Prayer): Boolean {
        return NotificationController.alertType(prayer, notificationType) in blockedTypes
    }

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        android.Manifest.permission.POST_NOTIFICATIONS else android.Manifest.permission.INTERNET
    val permissionState: PermissionState = rememberPermissionState(permission) { granted ->
        // Once the user has declined twice, Android denies the request without showing anything
        if (!granted && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)) {
            showPermissionAlert = true
        }
    }

    LifecycleResumeEffect(permissionState.status.isGranted) {
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        blockedTypes = NotificationController.blockedTypes(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(notificationsAllowed, blockedTypes) {
        val prayer = pendingNotification
        if (prayer != null && notificationsAllowed && !isChannelBlocked(prayer)) {
            viewModel.setNotification(true, prayer)
            pendingNotification = null
        }
    }

    if (showPermissionAlert) {
        NotificationPermissionDialog(
            blockedType = pendingNotification
                ?.takeIf { notificationsAllowed && isChannelBlocked(it) }
                ?.let { NotificationController.alertType(it, notificationType) },
            dismiss = { showPermissionAlert = false},
            cancel = {
                showPermissionAlert = false
                pendingNotification = null
            }
        )
    }

    fun isCurrent(prayer: Prayer): Boolean {
        if (current == null || prayerDay == null) {
            return false
        }

        return current == prayerDay.prayerTimesMap[prayer]
    }

    Column {
        Prayer.entries.forEach { prayer ->
            PrayerRowDivider()
            PrayerRow(
                prayer = prayer.title(),
                adhan = prayerDay?.adhanTime(prayer),
                iqamah = prayerDay?.iqamahTime(prayer),
                current = isCurrent(prayer),
                displayAlarm = true,
                notificationEnabled = notificationsAllowed && !isChannelBlocked(prayer) && notificationsEnabled[prayer] == true,
                toggleAction = {
                    if (!it) {
                        viewModel.setNotification(false, prayer)
                    } else {
                        if (notificationsAllowed && !isChannelBlocked(prayer)) {
                            viewModel.setNotification(true, prayer)
                        } else if (permissionState.status.isGranted || permissionState.status.shouldShowRationale) {
                            pendingNotification = prayer
                            showPermissionAlert = true
                        } else {
                            pendingNotification = prayer
                            permissionState.launchPermissionRequest()
                        }
                    }
                }
            )
        }

        if (showTaraweeh) {
            PrayerRowDivider()
            Box(modifier = Modifier.alpha(taraweehAlpha)) {
                PrayerRow(
                    prayer = "Taraweeh",
                    adhan = null,
                    iqamah = prayerDay?.iqamah?.taraweeh,
                    current = false,
                    displayAlarm = false,
                    notificationEnabled = false,
                    toggleAction = { }
                )
            }
        }
    }
}
