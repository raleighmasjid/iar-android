package com.madinaapps.iarmasjid.composable.prayer

import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.madinaapps.iarmasjid.model.NotificationType
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.utils.NotificationController
import com.madinaapps.iarmasjid.utils.canAskForNotifications

/**
 * @property isBlocked Whether system settings stop a prayer's alert from showing.
 * @property request Asks the user to unblock a prayer's alert.
 */
class PrayerAlertPermission(val isBlocked: (Prayer) -> Boolean, val request: (Prayer) -> Unit)

/**
 * @param sound The selected adhan sound. Each sound can be blocked separately in system settings.
 * @param onUnblocked Called once the user has unblocked the prayer they were asked about.
 */
@Composable
fun rememberPrayerAlertPermission(sound: NotificationType, onUnblocked: (Prayer) -> Unit): PrayerAlertPermission {
    val context = LocalContext.current
    val activity = LocalActivity.current

    var blockedTypes by remember { mutableStateOf(NotificationController.blockedTypes(context)) }
    var requestedPrayer by remember { mutableStateOf<Prayer?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    fun isBlocked(prayer: Prayer) = NotificationController.alertType(prayer, sound) in blockedTypes

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Once the user has declined twice, Android denies the request without showing anything
        if (!granted && activity?.canAskForNotifications() == true) {
            showDialog = true
        }
    }

    LifecycleResumeEffect(Unit) {
        blockedTypes = NotificationController.blockedTypes(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(blockedTypes) {
        val prayer = requestedPrayer
        if (prayer != null && !isBlocked(prayer)) {
            requestedPrayer = null
            onUnblocked(prayer)
        }
    }

    val prayer = requestedPrayer
    if (showDialog && prayer != null) {
        NotificationPermissionDialog(
            type = NotificationController.alertType(prayer, sound),
            dismiss = { showDialog = false },
            cancel = {
                showDialog = false
                requestedPrayer = null
            }
        )
    }

    return PrayerAlertPermission(
        isBlocked = ::isBlocked,
        request = {
            requestedPrayer = it
            if (activity?.canAskForNotifications() == true) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                showDialog = true
            }
        }
    )
}
