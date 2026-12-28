package com.madinaapps.iarmasjid.utils

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.madinaapps.iarmasjid.MainActivity
import com.madinaapps.iarmasjid.R
import com.madinaapps.iarmasjid.ui.theme.AppColors
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

class IarFirebaseMessagingService : FirebaseMessagingService() {
    private companion object {
        const val MAX_IMAGE_SIZE = 1024
        const val IMAGE_TIMEOUT_MS = 8_000L
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val notification = remoteMessage.notification
        val data = remoteMessage.data

        val title = notification?.title ?: data[NotificationLinkHandler.TITLE_KEY]
        val body = notification?.body ?: data["body"]
        val webDestination = NotificationLinkHandler.parseLink(
            link = NotificationLinkHandler.chooseLink(
                url = data[NotificationLinkHandler.URL_KEY],
                link = data[NotificationLinkHandler.LINK_KEY],
                firebaseLink = notification?.link?.toString()
            ),
            title = data[NotificationLinkHandler.TITLE_KEY] ?: title
        )

        if (title == null && body == null && webDestination == null) {
            return
        }

        NotificationController.setupNotificationChannels(applicationContext)

        val contentIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (webDestination != null) {
                putExtra(NotificationLinkHandler.URL_KEY, webDestination.url)
                putExtra(NotificationLinkHandler.TITLE_KEY, webDestination.title)
            }
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            UUID.randomUUID().hashCode(),
            contentIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val channelId = resolveChannelId(notification?.channelId)
        val displayTitle = title ?: getString(R.string.app_name)
        val image = notification?.imageUrl?.let { loadImage(it.toString()) }

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(AppColors.primaryFixed.toArgb())
            .setContentTitle(displayTitle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .apply {
                if (!body.isNullOrBlank()) {
                    setContentText(body)
                    setStyle(NotificationCompat.BigTextStyle().bigText(body))
                }
                if (image != null) {
                    setLargeIcon(image)
                    setStyle(
                        NotificationCompat.BigPictureStyle()
                            .bigPicture(image)
                            .bigLargeIcon(null as Bitmap?)
                            .setSummaryText(body)
                    )
                }
            }

        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            NotificationManagerCompat.from(this)
                .notify(UUID.randomUUID().hashCode(), builder.build())
        }
    }

    /** Runs on Firebase's background thread, which has to finish soon after a message arrives. */
    private fun loadImage(url: String): Bitmap? {
        val request = ImageRequest.Builder(this)
            .data(url)
            .size(MAX_IMAGE_SIZE)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .build()
        return runBlocking {
            withTimeoutOrNull(IMAGE_TIMEOUT_MS) { imageLoader.execute(request).drawable?.toBitmap() }
        }
    }

    private fun resolveChannelId(requestedChannelId: String?): String {
        if (requestedChannelId.isNullOrBlank()) {
            return NotificationController.GENERAL_CHANNEL_ID
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(requestedChannelId) == null) {
                return NotificationController.GENERAL_CHANNEL_ID
            }
        }
        return requestedChannelId
    }
}
