package com.madinaapps.iarmasjid.utils

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri

/** WebView can't display PDFs, so these need to open outside the app. */
fun isPdfUrl(url: String): Boolean {
    return url.substringBefore('#').substringBefore('?').endsWith(".pdf", ignoreCase = true)
}

fun Context.openInBrowser(url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    try {
        startActivity(intent)
    } catch (e: Exception) {
        Log.d("INFO", "Unable to open $url: $e")
    }
}
