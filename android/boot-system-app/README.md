# TruX Boot Agent

## Purpose

Starts a small privileged foreground system service after device boot and keeps it sticky until Android stops it.

## Boot sequence

1. `BOOT_COMPLETED` or `LOCKED_BOOT_COMPLETED` is delivered.
2. `BootCompletedReceiver` validates the action.
3. `BootAgentService` starts as a foreground service.
4. Android sees the boot agent in `START_STICKY` mode.
5. The service survives app process recreation; it does not itself survive a real system shutdown.

## AOSP placement

Place this module under:

```text
packages/apps/TruXBootAgent
```

Add it to the target product makefile:

```text
PRODUCT_PACKAGES += TruXBootAgent
```

Sign with the platform certificate only if the target explicitly requires privileged/system UID behavior. `android:persistent="true"` is not a substitute for a boot receiver and is not required for this implementation.

## Verification

With an AOSP emulator or hardware target:

```text
adb install -r TruXBootAgent.apk
adb reboot
adb logcat -d -s TruXBootAgent
adb shell dumpsys activity services com.togg.trux.boot/.BootAgentService
```

Expected log:

```text
I TruXBootAgent: TruX boot agent is active
```
