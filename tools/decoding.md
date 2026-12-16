# Decoding captures & the ECEF GPS trick

## ECEF → lat/lon (recovering a usable route)

The plain `lat=/lon=` values in the DLT log are truncated to ~2 decimals
(≈1 km), useless for a route. The same `gpsd` log also emits **ECEF**
(earth-centred Cartesian) coordinates at full precision in
`UBX-NAV-POSECEF` lines. Convert them with the standard WGS84 (Bowring) formula:

```python
import math
A = 6378137.0; F = 1/298.257223563; B = A*(1-F)
E2 = 1-(B*B)/(A*A); EP2 = (A*A-B*B)/(B*B)

def ecef_to_latlon(x, y, z):
    p = math.hypot(x, y)
    th = math.atan2(z*A, p*B)
    lat = math.atan2(z + EP2*B*math.sin(th)**3, p - E2*A*math.cos(th)**3)
    lon = math.atan2(y, x)
    return math.degrees(lat), math.degrees(lon)
```

**Always drop low-accuracy fixes** (`pAcc > 50`) — cold-start placeholders
(`x≈6378137, y=0, z=0`) otherwise produce points in the ocean / wrong city.

The same conversion is implemented on-device in
[`GeoUtil.kt`](../CarTrips/app/src/main/java/com/car/dlt/GeoUtil.kt).

## Replaying a raw capture to decode with GENIVI tools

A raw socket capture is a DLT **network** stream (no storage headers), so
`dlt-convert` won't read it directly. Serve it on a local port and point
`dlt-receive` at it:

```bash
ncat -l 127.0.0.1 4949 --send-only < capture.dlt &
dlt-receive -a -p 4949 127.0.0.1 > decoded.txt
```

## Building a route map from a decoded log

Extract ECEF points, convert, filter by `pAcc`, and draw a speed-coloured
polyline on OpenStreetMap (e.g. with Leaflet). The app's trip view
([`CarTrips/app/src/main/assets/trip.html`](../CarTrips/app/src/main/assets/trip.html))
does exactly this — a Strava-style gradient from slow (blue) to fast (red).
