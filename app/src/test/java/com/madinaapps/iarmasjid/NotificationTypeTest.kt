package com.madinaapps.iarmasjid

import org.junit.Assert
import org.junit.Test
import com.madinaapps.iarmasjid.model.NotificationType

class NotificationTypeTest {
    @Test
    fun isSaadEnumWorking() {

        val saad = NotificationType.SAADALGHAMIDI
        Assert.assertEquals("Saad Al-Ghamdi", saad.title())
        Assert.assertEquals("org.raleighmasjid.iar.b1.SAAD_ALGHAMIDI", saad.channelId())
    }

    @Test
    fun isSilentEnumWorking() {
        val silent = NotificationType.SILENT
        Assert.assertEquals("Silent", silent.title())
        Assert.assertEquals("org.raleighmasjid.iar.b1.SILENT", silent.channelId())
    }
}