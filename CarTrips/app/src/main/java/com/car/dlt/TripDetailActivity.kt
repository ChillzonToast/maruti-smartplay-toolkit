package com.car.dlt

import android.app.Activity
import android.os.Bundle
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject

// Shows one trip as a rich WebView: Strava-style speed-gradient route map +
// speed chart + stat tiles. The map/chart libraries and tiles load from the
// web, so view trips when the phone has normal internet (not the car hotspot).
class TripDetailActivity : Activity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val wv = WebView(this)
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        setContentView(wv)

        val id = intent.getStringExtra("id") ?: return finish()
        val trip = TripStore.load(this, id) ?: return finish()
        title = "Trip"

        val pts = JSONArray()
        for (p in trip.points) {
            val a = JSONArray(); a.put(p.lat); a.put(p.lon); a.put(p.kmh); pts.put(a)
        }
        val o = JSONObject()
        o.put("start", trip.startMs); o.put("end", trip.endMs)
        o.put("distanceKm", trip.distanceM / 1000); o.put("durationSec", trip.durationSec())
        o.put("maxKmh", trip.maxKmh); o.put("avgKmh", trip.movingAvgKmh)
        o.put("reverse", trip.reverseCount); o.put("maxSteering", trip.maxSteering)
        o.put("warnings", JSONArray(trip.warnings.toList())); o.put("points", pts)

        wv.webViewClient = object : android.webkit.WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                wv.evaluateJavascript("render(${o})", null)
            }
        }
        wv.loadUrl("file:///android_asset/trip.html")
    }
}
