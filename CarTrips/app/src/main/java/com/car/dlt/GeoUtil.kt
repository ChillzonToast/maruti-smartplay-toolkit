package com.car.dlt

import kotlin.math.*

// WGS84 ECEF->geodetic (Bowring) and haversine distance. The head unit logs
// precise ECEF coordinates (UBX-NAV-POSECEF); plain lat/lon in the log is only
// 2 decimals, so we always derive position from ECEF.
object GeoUtil {
    private const val A = 6378137.0
    private const val F = 1 / 298.257223563
    private val B = A * (1 - F)
    private val E2 = 1 - (B * B) / (A * A)
    private val EP2 = (A * A - B * B) / (B * B)

    /** Returns [lat, lon] in degrees. */
    fun ecefToLatLon(x: Double, y: Double, z: Double): DoubleArray {
        val p = hypot(x, y)
        val th = atan2(z * A, p * B)
        val lat = atan2(z + EP2 * B * sin(th).pow(3), p - E2 * A * cos(th).pow(3))
        val lon = atan2(y, x)
        return doubleArrayOf(Math.toDegrees(lat), Math.toDegrees(lon))
    }

    /** Metres between two lat/lon points. */
    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return r * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
}
