# Signal catalog

Signals observed in the DLT stream, with the text pattern used to extract them.
Patterns are the ones used in
[`CaptureService.kt`](../CarTrips/app/src/main/java/com/car/dlt/CaptureService.kt).

## GPS (from the on-board `gpsd`, context `SYS/JOUR`)

| Signal | Pattern | Notes |
|---|---|---|
| Position (coarse) | `lat=<d> lon=<d>` | **only ~2 decimals (~1 km)** — not usable for routes |
| Position (precise) | `ECEF x=<x> y=<y> z=<z> pAcc=<m>` | metre-level; convert ECEF→lat/lon (see tools/decoding.md) |
| Speed over ground | `speed=<m/s>` | Doppler-derived; × 3.6 for km/h |
| Fix mode | `mode=<n>` | ≥ 2 means a fix |
| Satellites | `used=<n>` | |

> Always filter GPS by accuracy: discard points with `pAcc > 50` — the receiver
> emits a no-fix placeholder (`x≈6378137, y=0, z=0, pAcc≈6.5e6`) during cold start
> that otherwise scatters junk points across the map.

## Vehicle data (`VDFU`, `MFU`, telltale cluster)

| Signal | Pattern |
|---|---|
| Average speed (trip computer) | `AverageSpeed: value: <n>` |
| Driving range / distance-to-empty | `DrivingRange: value: <n>` |
| Reverse gear + camera | `[Reverse] Gear: <g> , CamOn: <o> , CamSignalType: <t> , CamConnected: <c>` |
| Steering angle | `SteringAngle <signed>` (note the firmware's spelling) |
| Warning telltales | `(CAUTION\|WARNING),<NAME>,<active>,...` |

Observed telltales: `DOORAJAR, PARKINGBRAKE, SEATBELT, LOWFUEL, LOWCNG,
KEYFOBBATTERY, FREEZEROAD, TPMS, PARKINGASSIST, ENGINE, TRANSMISSION, AIRBAG,
ABS, WATERTEMPERATURE, EPS, ESP, CLIMATE`.

## Other

| Signal | Pattern |
|---|---|
| Illumination / day-night dimming | `IlluminationStatus from CAN` |
| Cabin temperature | `Average temperature, oC: <n>` |
| ACC power / ignition | `GET_ACC_PWR_ON_FEEDBACK` |
| CAN link status | `CANStatus: <n>` |
| Vehicle variant code | `CAN VehicleVariant <n>` |

## Notes

- `FU:<n>` numbers in `Rx/Tx: Action, FU:<n>, ID:<n>, Val:<n>` lines are the
  internal functional-unit message IDs.
- The rear camera is a direct analog (NTSC) input; it is **not** available as a
  network video stream — `CamConnected: 1` only indicates presence.
