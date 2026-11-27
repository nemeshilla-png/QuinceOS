# QuinceOS (Android, Kotlin/Compose)

Insert only the boot files a target needs, then launch QEMU. Display is QEMU's framebuffer over VNC
(rendered by the app on a Canvas), so Android's GPU is not used.

## You must supply
1. A QEMU build for Android arm64 that includes the iOS machine support you want (e.g. a t8030 fork).
   Put it at `app/src/main/jniLibs/arm64-v8a/libqemu-system-aarch64.so` (and `libqemu-system-arm.so` for 32-bit).
   Android only allows executing binaries from that folder.
2. Your own firmware files (kernelcache, DeviceTree, ramdisk, etc.) extracted from an IPSW you own.

## Adding targets
Edit `app/src/main/assets/profiles.json`. Each slot is a boot file with a QEMU flag template:
- `"kind":"arg"` -> becomes a CLI argument, e.g. `-kernel {path}`
- `"kind":"machineOpt"` -> appended to `-M`, e.g. `trustcache-filename={path}`

The shipped profiles are templates: verify machine names and flags against the fork you build.
Open in Android Studio and run on an arm64 device.
