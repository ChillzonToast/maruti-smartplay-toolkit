# The diagnostic (DLT) stream

The head unit runs a **GENIVI DLT (Diagnostic Log and Trace)** daemon on
**TCP port 3490**, reachable over the vehicle's Wi-Fi hotspot. It streams the
system's verbose diagnostic log. The Car Trips app and the PC tooling both read
this stream.

## Reading it (PC)

With GENIVI DLT tools installed (`dlt-daemon`/`dlt-tools` package):

```bash
dlt-receive -a 192.168.41.1
```

Each line decodes to:

```
<date> <time> <dlt-ts> <counter> <ECU> <APID> <CTID> <type> <level> [payload]
```

- `APID` = application/functional unit (e.g. `VDFU` vehicle data, `MFU` media)
- `CTID` = context within that unit
- `[payload]` = the message text

The stream is extremely chatty (the tuner and view components dominate); filter
by `APID`/`CTID` to get useful signals. See [`signals.md`](signals.md).

## Reading it (on-device, Car Trips)

The app implements a minimal DLT **network**-protocol parser
([`DltParser.kt`](../CarTrips/app/src/main/java/com/car/dlt/DltParser.kt)). Frames
are located by the 16-bit big-endian length in the standard header, so framing
never depends on decoding the payload:

```
[ 4-byte BE length ][ 1-byte type ][ optional ECU/session/timestamp ]
[ extended header: MSIN, NOAR, APID(4), CTID(4) ][ verbose arguments ]
```

For each verbose message the parser reconstructs the text and applies the
signal regexes in
[`CaptureService.kt`](../CarTrips/app/src/main/java/com/car/dlt/CaptureService.kt).

## Decoding a saved capture

A raw capture (bytes straight off the socket) is a DLT **network** stream, not a
storage file, so `dlt-convert` (which expects storage headers) won't read it.
Replay it to a local port instead:

```bash
ncat -l 127.0.0.1 4949 --send-only < capture.dlt &
dlt-receive -a -p 4949 127.0.0.1 > decoded.txt
```
