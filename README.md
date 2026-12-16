# Maruti SmartPlay Studio Toolkit

Reverse-engineering notes and an open telemetry app for the **Maruti Suzuki SmartPlay Studio** infotainment head unit — Clarion **PS-4740G-A**, Telechips **TCC8971**, GENIVI/embedded-Linux.

This is the first public documentation of this unit, plus **Car Trips**, an Android app that reads the head unit's own diagnostic stream over its Wi-Fi hotspot to log drives — routes, speed, fuel, warnings — with no OBD dongle.

> ⚠️ **Use only on a vehicle you own.** Everything here was developed and tested by the author on their own car, on the car's own local network. Do not use it against any vehicle, device, or network you do not own and have authorization to test.

---

## What's here

| Path | Contents |
|---|---|
| [`CarTrips/`](CarTrips/) | The Android app (Kotlin, Gradle) — live dashboard, auto-saved trips, Strava-style route maps |
| [`docs/hardware.md`](docs/hardware.md) | Hardware teardown: SoC, board, storage, boot, partition map |
| [`docs/dlt-port.md`](docs/dlt-port.md) | The diagnostic (DLT) stream: what it is, how to read it |
| [`docs/signals.md`](docs/signals.md) | Signal catalog — the vehicle/GPS data the unit exposes |
| [`tools/decoding.md`](tools/decoding.md) | Decoding captures on a PC + the ECEF GPS-precision trick |
| [`SECURITY.md`](SECURITY.md) | Security note (coordinated disclosure in progress) |

## The app — Car Trips

A single foreground service reads the head unit's **DLT** log stream (TCP 3490) while you're joined to the car's Wi-Fi hotspot, parses it on-device, and:

- **Live dashboard** — GPS speed, distance, gear/reverse, fuel range, GPS fix, steering.
- **Auto-saved trips** — each drive is saved when the car powers off (the hotspot drops).
- **Strava-style route map** — speed-gradient polyline on OpenStreetMap, built from the unit's **precise ECEF GPS** (the plain lat/lon in the log is only ~1 km; ECEF conversion recovers metre-level accuracy), plus a speed chart and trip stats.

### Screenshots

<p>
<img src="docs/screenshots/trip-history.jpg" width="31%" alt="Trip history" />
<img src="docs/screenshots/route-map.jpg" width="31%" alt="Strava-style route map" />
<img src="docs/screenshots/live-dashboard.jpg" width="31%" alt="Live dashboard" />
</p>

*Left: each drive auto-saved with distance, duration, top speed. Middle: Strava-style speed-gradient route map with a speed chart. Right: the live dashboard while driving (GPS coordinates shown are a placeholder).*

### Build

Open `CarTrips/` in Android Studio and Run, or with a local Gradle + SDK:

```bash
cd CarTrips
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Requires Android SDK (compileSdk 34), JDK 17+, and Gradle 8.7+. Minimal app — no third-party dependencies beyond `androidx.core`.

### Use

1. Join the car's Wi-Fi hotspot on your phone.
2. Open Car Trips → **Start capture**.
3. Drive. The trip auto-saves when the car turns off.
4. Tap a trip for the route map (view later on normal internet — the map tiles need a network the car hotspot doesn't provide).

## The unit, in one table

| | |
|---|---|
| Model | Clarion PS-4740G-A (part `3A102-75T00`) |
| SoC | Telechips TCC8971 (quad Cortex-A7, Mali GPU) |
| OS | Embedded Linux (Yocto), kernel 3.18.24, GENIVI stack |
| Storage | 8 GB eMMC, 18 partitions |
| Audio / touch | AKM AK4601 codec, FocalTech FT5422 touch |
| Projection | Wireless CarPlay + Android Auto, SmartDeviceLink, Miracast |
| Debug | GENIVI DLT on TCP 3490; UART console on `ttyS0` @ 115200 |

See [`docs/hardware.md`](docs/hardware.md) for the full teardown.

## Contributing

Other Maruti/Suzuki variants (`75T1`, `75T2`, `55UA`, …) likely share this platform. PRs adding other models, firmware versions, or signal IDs are welcome.

## License

MIT — see [`LICENSE`](LICENSE). Published tools and documentation only; **no vendor firmware or decrypted vendor code is included or redistributed.**
