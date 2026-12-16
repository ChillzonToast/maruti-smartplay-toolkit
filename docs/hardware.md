# Hardware & platform teardown

All values observed on a SmartPlay Studio unit running firmware `75T0.07.50`
(build `AXMYED129753-0750`). Other `75Txx` / `55xx` variants likely share the
platform.

## Identity

| Field | Value |
|---|---|
| Head unit model | Clarion **PS-4740G-A** |
| Maruti part number | `3A102-75T00` |
| Board | Telechips **TCC8971** "LCN Board SV2.0" |
| Firmware | `75T0.07.50` |

## SoC / silicon

| Component | Part |
|---|---|
| SoC | Telechips **TCC8971** |
| CPU | Quad-core ARM **Cortex-A7** (32-bit) |
| GPU | ARM **Mali** (driver r8p1) |
| RAM | ~1 GB (≈700 MB usable, ~300 MB reserved for video/DSP) |
| Storage | **8 GB eMMC** (`8GUF4R`) |
| Audio codec | AKM **AK4601** (+ SPDIF, CDIF) |
| Touchscreen | FocalTech **FT5422** capacitive |

## Operating system

- Embedded **Linux**, built with **Yocto** (`cortexa7-neon-telechips-linux-gnueabi`)
- Kernel **3.18.24** (Telechips BSP)
- **GENIVI** automotive middleware: AudioManager (Arkamys tuning), DLT, CommonAPI,
  Persistence Client Library, Node State Manager
- **ConnMan** networking, **hostapd** Wi-Fi AP
- Voice: **Nuance** engine (TTS voice "Sangeeta", India English)
- Projection: wireless **CarPlay** + **Android Auto**, **SmartDeviceLink**, **Miracast**

## Boot / kernel command line

```
console=ttyS0,115200n8  root=/dev/mmcblk0p13 ro rootfstype=ext4 rootwait noinitrd
androidboot.mode=emmc  androidboot.dignostic=  androidboot.memtype=2
```

A **UART serial console** is exposed on **`ttyS0` @ 115200 8N1**. The SoC also
exposes `ttyS1`–`ttyS5`.

## eMMC partition map (18 partitions)

```
p1  boot        p2  recovery    p3  update      p4  misc
p5  snapshot    p6  splash      p7  home        p8  dtb
p9  dtbrec      p10 swdsp       p11 cache       p12 product
p13 system(root) p14 offdiag    p15 persist     p16 backup
p17 appsdata (/apps_data)       p18 userdata
```

## Functional units (software components)

The HMI is composed of "Functional Units" that communicate over an internal
message bus. Observed APIDs include: `TUFU` tuner, `MFU` media, `VDFU` vehicle
data, `PHFU` phone, `CLFU` clock, `BTFW` Bluetooth, `RVCD`
(RVC/RPAS/RCTA/dynamic-guideline rendering), `VAFU` voice, `RAMA`/`RASE` radio,
`PIPC` power-processor IPC, `SEFU` security, `NSM` node-state-manager,
`PERS` persistence, `SDLS` SmartDeviceLink, `DABS`/`DRMS` digital radio.

## Exposed network ports (vehicle hotspot, 192.168.41.1)

| Port | Service |
|---|---|
| 22/tcp | OpenSSH 7.3 |
| 53/tcp,udp | dnsmasq 2.71 (DHCP/DNS) |
| 1221/tcp, 29101/tcp | `MsgTransceiverTCP` internal broker |
| 3490/tcp | **GENIVI DLT** diagnostic log stream |
| 7000/tcp | AirPlay/AirTunes receiver |
