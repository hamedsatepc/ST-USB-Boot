# ST USB Boot

An Android USB image writer for compatible OTG mass-storage devices.

**Current candidate:** 1.0.1  
**Application ID:** `com.hamedsatepc.stusbboot`  
**Minimum Android:** 8.0 (API 26)  
**Target Android:** API 35

## Implemented
- Select ISO, IMG, RAW and BIN disk-image files through Android's Storage Access Framework.
- Detect compatible USB Mass Storage Bulk-Only Transport devices.
- Request USB permission and explicitly confirm destructive writes.
- Write raw image data in sector-aligned blocks.
- Flush the device and verify the written image using SHA-256 readback.
- Show write / verify progress and keep the screen awake while writing.
- No account, internet connection, or broad storage permission is required for the core workflow.

## Hardware and image limits
- Requires Android USB Host support and a compatible OTG adapter.
- USB target must expose USB Mass Storage BOT (SCSI transparent, protocol 0x50) with 512-byte logical sectors.
- Current capacity command supports devices below 2 TiB.
- Raw writing does not convert an ISO into a bootable layout. Only images designed to be written as raw / hybrid disk images are expected to boot. Arbitrary Windows ISOs are not guaranteed to work.
- Android may keep the device mounted or hold its interface. Eject/unmount the drive in Android before writing.
- Any write erases existing data. An interrupted or failed write can leave the drive incomplete.
- Physical device testing is required; compatibility depends on the phone, Android version, OTG adapter, flash controller and image.

## Build
GitHub Actions runs on every push and can also be started manually:
1. Open the repository's Actions tab.
2. Select **Build Android APK** and run the workflow.
3. Download `ST-USB-Boot-test` for device testing.
4. Download `ST-USB-Boot-release-unsigned` only as an intermediate artifact.

The workflow verifies the debug APK signature using Android `apksigner` and prints package metadata. Configure the repository Actions secrets documented in [RELEASE_SIGNING_FA.md](RELEASE_SIGNING_FA.md) to create the signed release APK artifact.

## Publishing
- [Persian Myket listing draft and pre-release checklist](PUBLISHING_FA.md)
- [Secure release signing guide](RELEASE_SIGNING_FA.md)

A successful CI build is not a substitute for testing on real Android phones and USB drives. Do not publish until OTG writing, readback verification, failure handling, and boot compatibility have been tested.
