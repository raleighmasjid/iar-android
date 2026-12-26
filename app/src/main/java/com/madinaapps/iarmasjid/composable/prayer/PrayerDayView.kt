package com.madinaapps.iarmasjid.composable.prayer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madinaapps.iarmasjid.model.Prayer
import com.madinaapps.iarmasjid.model.PrayerTime
import com.madinaapps.iarmasjid.model.json.PrayerDay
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

@Composable
fun PrayerDayView(prayerDay: PrayerDay?, current: PrayerTime?, showTaraweeh: Boolean, viewModel: SettingsViewModel = hiltViewModel()) {
    val taraweehAlpha = if (prayerDay?.hasTaraweeh() == true) 1.0f else 0.8f

    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val notificationType by viewModel.notificationType.collectAsStateWithLifecycle()
    val alertPermission = rememberPrayerAlertPermission(notificationType) { prayer ->
        viewModel.setNotification(true, prayer)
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
                notificationEnabled = notificationsEnabled[prayer] == true && !alertPermission.isBlocked(prayer),
                toggleAction = { enabled ->
                    if (enabled && alertPermission.isBlocked(prayer)) {
                        alertPermission.request(prayer)
                    } else {
                        viewModel.setNotification(enabled, prayer)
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
