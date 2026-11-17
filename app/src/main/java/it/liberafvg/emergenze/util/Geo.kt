package it.liberafvg.emergenze.util

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Distanza in linea d'aria (km), formula dell'emisenoverso. Calcolata solo sul telefono. */
fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(a))
}

fun formatKm(km: Double): String =
    if (km < 1) "${(km * 1000).toInt()} m" else String.format(java.util.Locale.ITALY, "%.1f km", km)
