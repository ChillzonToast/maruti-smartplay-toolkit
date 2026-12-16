package com.car.dlt

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// A sampled track point.
data class TrackPt(val t: Long, val lat: Double, val lon: Double, val kmh: Double)

// One drive. Points are precise (ECEF-derived) GPS samples with speed.
class Trip(
    val id: String,
    var startMs: Long,
    var endMs: Long,
    val points: MutableList<TrackPt> = mutableListOf(),
    var distanceM: Double = 0.0,
    var maxKmh: Double = 0.0,
    var movingAvgKmh: Double = 0.0,
    var reverseCount: Int = 0,
    var maxSteering: Int = 0,
    var warnings: MutableSet<String> = linkedSetOf()
) {
    fun durationSec() = ((endMs - startMs) / 1000).coerceAtLeast(0)

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("startMs", startMs); o.put("endMs", endMs)
        o.put("distanceM", distanceM); o.put("maxKmh", maxKmh); o.put("movingAvgKmh", movingAvgKmh)
        o.put("reverseCount", reverseCount); o.put("maxSteering", maxSteering)
        o.put("warnings", JSONArray(warnings.toList()))
        val pts = JSONArray()
        for (p in points) {
            val a = JSONArray(); a.put(p.t); a.put(p.lat); a.put(p.lon); a.put(p.kmh); pts.put(a)
        }
        o.put("points", pts)
        return o
    }

    companion object {
        fun fromJson(o: JSONObject): Trip {
            val t = Trip(o.getString("id"), o.getLong("startMs"), o.getLong("endMs"))
            t.distanceM = o.optDouble("distanceM"); t.maxKmh = o.optDouble("maxKmh")
            t.movingAvgKmh = o.optDouble("movingAvgKmh"); t.reverseCount = o.optInt("reverseCount")
            t.maxSteering = o.optInt("maxSteering")
            val w = o.optJSONArray("warnings"); if (w != null) for (i in 0 until w.length()) t.warnings.add(w.getString(i))
            val pts = o.optJSONArray("points")
            if (pts != null) for (i in 0 until pts.length()) {
                val a = pts.getJSONArray(i)
                t.points.add(TrackPt(a.getLong(0), a.getDouble(1), a.getDouble(2), a.getDouble(3)))
            }
            return t
        }
    }
}

object TripStore {
    private fun dir(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "trips").apply { mkdirs() }

    fun save(ctx: Context, trip: Trip) {
        File(dir(ctx), "${trip.id}.json").writeText(trip.toJson().toString())
    }

    fun list(ctx: Context): List<Trip> =
        (dir(ctx).listFiles { f -> f.extension == "json" } ?: emptyArray())
            .mapNotNull { runCatching { Trip.fromJson(JSONObject(it.readText())) }.getOrNull() }
            .sortedByDescending { it.startMs }

    fun load(ctx: Context, id: String): Trip? =
        File(dir(ctx), "$id.json").takeIf { it.exists() }
            ?.let { runCatching { Trip.fromJson(JSONObject(it.readText())) }.getOrNull() }

    fun delete(ctx: Context, id: String) { File(dir(ctx), "$id.json").delete() }
}
