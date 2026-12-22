# ST USB Boot

Android USB image writer, version 1.0.0 (initial implementation).

## Features
- Select a local ISO or IMG using Android's document picker.
- Discover USB mass-storage devices over OTG and request permission.
- Explicit destructive-write confirmation, progress, and SHA-256 readback verification.
- Custom dark UI and icon. No internet permission.

## Limitations
Requires USB host and a compatible SCSI transparent Bulk-Only Transport drive with 512-byte sectors, below 2 TiB. Android may keep a drive mounted or deny interface access; eject it in Android before trying. Only raw disk images and hybrid ISOs that are already bootable as raw images are supported. This does not convert arbitrary Windows ISOs, create multiboot drives, or guarantee UEFI/BIOS compatibility. Writing destroys data. Test on a spare drive first. No root required where Android permits USB access. A failed or interrupted write can leave the drive unusable until rewritten.

## Build
GitHub Actions > Build Android APK > artifacts. Debug APK is for testing only. Release APK is unsigned; sign with a dedicated release keystore before distribution. Never commit keystores or passwords. Test on physical hardware before publishing.
