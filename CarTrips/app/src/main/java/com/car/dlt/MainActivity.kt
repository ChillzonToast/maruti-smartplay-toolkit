package com.car.dlt

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {

    private val h = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var svcBtn: Button
    private lateinit var liveBox: LinearLayout
    private lateinit var speed: TextView
    private val liveVals = HashMap<String, TextView>()
    private lateinit var tripList: LinearLayout
    private val dateFmt = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)

        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(44, 56, 44, 44) }
        scroll.addView(root)

        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply { text = "Car Trips"; textSize = 24f
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        root.addView(head)

        status = TextView(this).apply { text = "Join the car Wi-Fi, then Start"; textSize = 13f; setPadding(0, 6, 0, 12) }
        root.addView(status)

        svcBtn = Button(this).apply { text = "Start capture"; textSize = 17f
            setOnClickListener { toggleService() } }
        root.addView(svcBtn)

        // live dashboard (compact)
        liveBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 24, 0, 8); visibility = View.GONE }
        liveBox.addView(TextView(this).apply { text = "LIVE"; textSize = 12f; setTextColor(Color.GRAY) })
        speed = TextView(this).apply { text = "–"; textSize = 48f }
        liveBox.addView(speed)
        liveBox.addView(TextView(this).apply { text = "km/h (GPS)"; textSize = 12f; setTextColor(Color.GRAY); setPadding(0,0,0,10) })
        for (k in listOf("Distance", "Gear", "Fuel range", "GPS", "Steering")) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 10, 0, 10) }
            row.addView(TextView(this).apply { text = k; setTextColor(Color.GRAY); textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            val v = TextView(this).apply { text = "–"; textSize = 16f; gravity = Gravity.END }
            liveVals[k] = v; row.addView(v); liveBox.addView(row)
        }
        root.addView(liveBox)

        root.addView(TextView(this).apply { text = "Trips"; textSize = 18f; setPadding(0, 28, 0, 8) })
        tripList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(tripList)

        setContentView(scroll)
    }

    private fun toggleService() {
        val act = if (CaptureState.running) CaptureService.ACTION_STOP else CaptureService.ACTION_START
        val i = Intent(this, CaptureService::class.java).setAction(act)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    override fun onResume() { super.onResume(); refreshTrips(); tick.run() }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }

    private val tick = object : Runnable {
        override fun run() { renderLive(); h.postDelayed(this, 500) }
    }

    private fun renderLive() {
        val s = CaptureState
        svcBtn.text = if (s.running) "Stop capture" else "Start capture"
        status.text = s.status
        val driving = s.running && s.gpsLat != 0.0
        liveBox.visibility = if (s.running) View.VISIBLE else View.GONE
        speed.text = if (s.gpsSpeedKmh >= 0) "%.0f".format(s.gpsSpeedKmh) else "–"
        liveVals["Distance"]?.text = "%.2f km".format(s.tripKm)
        liveVals["Gear"]?.apply {
            val inR = s.gear != 0 && s.gear != -1
            text = if (s.gear < 0) "–" else if (inR) "REVERSE" else "D/P"
            setTextColor(if (inR) Color.rgb(255,110,110) else Color.WHITE)
        }
        liveVals["Fuel range"]?.text = if (s.range >= 0) "${s.range} km${if (s.lowFuel) " ⚠" else ""}" else "–"
        liveVals["GPS"]?.text = if (s.gpsFix) "fix · ${s.sats} sats" else "searching…"
        liveVals["Steering"]?.text = if (s.steering != Int.MIN_VALUE) "${s.steering}" else "–"
    }

    private fun refreshTrips() {
        tripList.removeAllViews()
        val trips = TripStore.list(this)
        if (trips.isEmpty()) {
            tripList.addView(TextView(this).apply { text = "No trips yet. Join the car Wi-Fi, Start capture, then drive."
                setTextColor(Color.GRAY); textSize = 14f; setPadding(0, 8, 0, 8) })
            return
        }
        for (t in trips) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(32, 28, 32, 28)
                setBackgroundColor(0x11888888)
                val lp = LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, 20); layoutParams = lp
                isClickable = true
                setOnClickListener {
                    startActivity(Intent(this@MainActivity, TripDetailActivity::class.java).putExtra("id", t.id))
                }
            }
            card.addView(TextView(this).apply { text = dateFmt.format(Date(t.startMs)); textSize = 15f })
            val mins = t.durationSec() / 60
            card.addView(TextView(this).apply {
                text = "%.1f km  ·  %d min  ·  max %.0f km/h%s%s".format(
                    t.distanceM / 1000, mins, t.maxKmh,
                    if (t.reverseCount > 0) "  ·  R" else "",
                    if (t.warnings.isNotEmpty()) "  ·  ! ${t.warnings.size}" else "")
                textSize = 13f; setTextColor(Color.GRAY); setPadding(0, 6, 0, 0)
            })
            tripList.addView(card)
        }
    }
}
