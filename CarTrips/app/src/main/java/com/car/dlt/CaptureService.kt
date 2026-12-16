package com.car.dlt

import android.app.*
import android.content.Context
import android.content.Intent
import android.net.*
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.*
import kotlin.concurrent.thread

// Long-running foreground service. It keeps a connection to the car's Wi-Fi
// hotspot, captures the DLT stream, builds a Trip in memory while driving, and
// auto-saves it when the car powers off (socket drops). Then it waits and
// reconnects for the next drive — so trips are captured hands-free.
class CaptureService : Service() {

    private val host = "192.168.41.1"
    private val port = 3490
    @Volatile private var running = false
    private var wake: PowerManager.WakeLock? = null
    private var curTrip: Trip? = null
    private var lastPt: TrackPt? = null

    companion object {
        const val CH = "capture"
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"
        fun prefs(c: Context) = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopAll(); stopSelf(); return START_NOT_STICKY }
        if (running) return START_STICKY
        running = true
        CaptureState.running = true
        startForeground(1, notif("Waiting for car…"))
        wake = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cardlt:cap").apply { acquire() }
        connectLoop()
        return START_STICKY
    }

    // Capture from whatever Wi-Fi the phone is on. Join the car hotspot yourself,
    // then the service picks it up and records.
    private fun connectLoop() { captureThread() }

    private fun activeWifi(): Network? {
        val cm = getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    // --- Capture: reconnect each drive, build + save trips ---
    private fun captureThread() = thread {
        val parser = DltParser(::onMessage)
        val buf = ByteArray(32 * 1024)
        while (running) {
            val net = activeWifi()
            if (net == null) { CaptureState.status = "Join the car Wi-Fi…"; Thread.sleep(2500); continue }
            try {
                val sk = net.socketFactory.createSocket()
                sk.connect(InetSocketAddress(host, port), 8000)
                beginTrip()
                CaptureState.status = "Recording drive"
                val inp = sk.getInputStream()
                var lastNote = 0L
                while (running) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    CaptureState.bytes += n
                    parser.feed(buf, n)
                    val now = System.currentTimeMillis()
                    if (now - lastNote > 1500) { lastNote = now; updateNotif() }
                }
                sk.close()
            } catch (e: Exception) {
                CaptureState.status = "Idle (${e.message ?: "disconnected"})"
            }
            endTrip()          // car powered off / dropped -> save the drive
            Thread.sleep(3000) // then wait and try again for the next drive
        }
    }

    private fun beginTrip() {
        val id = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        curTrip = Trip(id, System.currentTimeMillis(), System.currentTimeMillis())
        lastPt = null
        CaptureState.reset(); CaptureState.startMs = System.currentTimeMillis()
    }

    private fun endTrip() {
        val t = curTrip ?: return
        t.endMs = System.currentTimeMillis()
        curTrip = null; lastPt = null
        // keep only meaningful drives
        if (t.points.size >= 5 && (t.distanceM > 100 || t.maxKmh > 5)) {
            val moving = t.points.filter { it.kmh > 3 }
            t.movingAvgKmh = if (moving.isNotEmpty()) moving.sumOf { it.kmh } / moving.size else 0.0
            TripStore.save(this, t)
            CaptureState.addEvent("Trip saved: %.1f km".format(t.distanceM / 1000))
        }
    }

    // --- signal extraction (no music) ---
    private var pendingKmh = -1.0
    private fun onMessage(apid: String, ctid: String, text: String) {
        if (text.isEmpty()) return
        CaptureState.msgs++
        val s = CaptureState
        try {
            reSpeed.find(text)?.let { pendingKmh = it.groupValues[1].toDouble() * 3.6; s.gpsSpeedKmh = pendingKmh }
            reMode.find(text)?.let { s.gpsFix = it.groupValues[1].toInt() >= 2 }
            reUsed.find(text)?.let { s.sats = it.groupValues[1].toInt() }
            reEcef.find(text)?.let {
                val x = it.groupValues[1].toDouble(); val y = it.groupValues[2].toDouble()
                val z = it.groupValues[3].toDouble(); val pa = it.groupValues[4].toDouble()
                if (pa <= 50 && !(x in 6378136.0..6378138.0 && y == 0.0)) addPoint(x, y, z)
            }
            reAvg.find(text)?.let { s.avgSpeed = it.groupValues[1].toInt() }
            reRange.find(text)?.let { s.range = it.groupValues[1].toInt() }
            reRev.find(text)?.let {
                val g = it.groupValues[1].toInt()
                if (g != 0 && s.gear == 0) { s.addEvent("Reverse"); curTrip?.let { t -> t.reverseCount++ } }
                s.gear = g; s.camOn = it.groupValues[2].toInt(); s.camConnected = it.groupValues[4].toInt()
            }
            reSteer.find(text)?.let {
                val a = it.groupValues[1].toInt(); s.steering = a
                curTrip?.let { t -> if (kotlin.math.abs(a) > kotlin.math.abs(t.maxSteering)) t.maxSteering = a }
            }
            reFuel.find(text)?.let { val on = it.groupValues[1] == "1"; if (on && !s.lowFuel) s.addEvent("Low fuel"); s.lowFuel = on; if (on) curTrip?.warnings?.add("Low fuel") }
            reWarn.find(text)?.let { val w = "${it.groupValues[1]}: ${it.groupValues[2]}"; s.addEvent(w); curTrip?.warnings?.add(w) }
        } catch (_: Exception) {}
    }

    private fun addPoint(x: Double, y: Double, z: Double) {
        val ll = GeoUtil.ecefToLatLon(x, y, z)
        if (ll[0] < -90 || ll[0] > 90) return
        val kmh = if (pendingKmh >= 0) pendingKmh else 0.0
        val pt = TrackPt(System.currentTimeMillis(), ll[0], ll[1], kmh)
        CaptureState.gpsLat = ll[0]; CaptureState.gpsLon = ll[1]
        val t = curTrip ?: return
        lastPt?.let { lp ->
            val d = GeoUtil.haversine(lp.lat, lp.lon, pt.lat, pt.lon)
            if (d > 2000) return   // junk jump, skip
            if (d in 0.5..2000.0) t.distanceM += d
        }
        if (kmh > t.maxKmh) t.maxKmh = kmh
        t.points.add(pt); lastPt = pt
        CaptureState.tripKm = t.distanceM / 1000
    }

    private fun stopAll() {
        running = false; CaptureState.running = false
        endTrip()
        try { wake?.release() } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun updateNotif() {
        val km = (curTrip?.distanceM ?: 0.0) / 1000
        val spd = if (CaptureState.gpsSpeedKmh >= 0) "%.0f km/h".format(CaptureState.gpsSpeedKmh) else "–"
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(1, notif("Recording  %.1f km  ·  %s".format(km, spd)))
    }

    private fun notif(text: String): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(NotificationChannel(CH, "Capture", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH) else Notification.Builder(this)
        return b.setContentTitle("Car Trips").setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation).setOngoing(true).setContentIntent(pi).build()
    }
}

private val reSpeed = Regex("speed=([0-9]+\\.[0-9]+)")
private val reMode = Regex("mode=([0-9]+)")
private val reUsed = Regex("used=([0-9]+)")
private val reEcef = Regex("ECEF x=([\\-0-9.]+) y=([\\-0-9.]+) z=([\\-0-9.]+) pAcc=([0-9.]+)")
private val reAvg = Regex("AverageSpeed: value: ([0-9]+)")
private val reRange = Regex("DrivingRange: value: ([0-9]+)")
private val reRev = Regex("\\[Reverse\\] Gear: ([0-9]+) , CamOn: ([0-9]+) , CamSignalType: ([0-9]+) , CamConnected: ([0-9]+)")
private val reSteer = Regex("SteringAngle (-?[0-9]+)")
private val reFuel = Regex("CAUTION,LOWFUEL,([01])")
private val reWarn = Regex("(WARNING),(ENGINE|TRANSMISSION|AIRBAG|ABS|EPS|ESP),1,")
