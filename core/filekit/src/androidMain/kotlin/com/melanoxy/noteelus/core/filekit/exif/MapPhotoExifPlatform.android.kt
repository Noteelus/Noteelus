package com.melanoxy.noteelus.core.filekit.exif

import android.media.ExifInterface
import java.io.ByteArrayInputStream

internal actual fun readPlatformPhotoExif(bytes: ByteArray): MapPhotoExif = runCatching {
    val exif = ByteArrayInputStream(bytes).use { ExifInterface(it) }
    val latLon = FloatArray(2)
    @Suppress("DEPRECATION")
    val hasGps = exif.getLatLong(latLon)
    var lat = if (hasGps) latLon[0].toDouble().takeIf { it.isFinite() && it in -90.0..90.0 } else null
    var lon = if (hasGps) latLon[1].toDouble().takeIf { it.isFinite() && it in -180.0..180.0 } else null
    if (lat == 0.0 && lon == 0.0) {
        val latRef = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF)
        val lonRef = exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF)
        if (latRef.isNullOrBlank() && lonRef.isNullOrBlank()) {
            lat = null
            lon = null
        }
    }
    val date = formatExifDate(
        exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            ?: exif.getAttribute(ExifInterface.TAG_GPS_DATESTAMP),
    )
    MapPhotoExif(lat = lat, lon = lon, date = date)
}.getOrDefault(MapPhotoExif())
