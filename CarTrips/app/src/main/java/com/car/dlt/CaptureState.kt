package com.car.dlt

// Shared live state between the capture service and the UI. All volatile so the
// UI thread can read while the capture thread writes. Values of -1 / MIN mean
// "not seen yet".
object CaptureState {
    @Volatile var running = false
    @Volatile var startMs = 0L
    @Volatile var bytes = 0L
    @Volatile var msgs = 0L
    @Volatile var filePath = ""
    @Volatile var status = "Idle"

    // Live vehicle signals
    @Volatile var gpsSpeedKmh = -1.0
    @Volatile var gpsLat = 0.0
    @Volatile var gpsLon = 0.0
    @Volatile var gpsFix = false
    @Volatile var sats = 0
    @Volatile var avgSpeed = -1
    @Volatile var range = -1
    @Volatile var gear = -1
    @Volatile var camOn = -1
    @Volatile var camConnected = -1
    @Volatile var steering = Int.MIN_VALUE
    @Volatile var lowFuel = false
    @Volatile var tripKm = 0.0

    // Recent notable events (ring buffer, newest first)
    val events = ArrayDeque<String>()
    @Synchronized fun addEvent(s: String) {
        events.addFirst(s)
        while (events.size > 8) events.removeLast()
    }
    @Synchronized fun eventsSnapshot(): List<String> = events.toList()

    fun reset() {
        bytes = 0; msgs = 0; gpsSpeedKmh = -1.0; gpsLat = 0.0; gpsLon = 0.0
        gpsFix = false; sats = 0; avgSpeed = -1; range = -1; gear = -1
        camOn = -1; camConnected = -1; steering = Int.MIN_VALUE
        lowFuel = false; tripKm = 0.0
        synchronized(this) { events.clear() }
    }
}
