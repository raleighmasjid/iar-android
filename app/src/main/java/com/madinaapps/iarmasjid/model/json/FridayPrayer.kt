package com.madinaapps.iarmasjid.model.json

import androidx.annotation.Keep
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@Keep
@JsonClass(generateAdapter = true)
data class FridayPrayer(
    val title: String,
    @Json(name = "shift_name")
    val shift: String,
    val time: String,
    val speaker: String,
    /** Null for a campus this version of the app doesn't know, which isn't shown */
    val campus: Campus?,
    val description: String,
    @Json(name = "image_url")
    val imageUrl: String
)