# Presenter Notes

## 1. TruX / Android Automotive

Introduce this as a runnable case-study application plus platform integration preparation. Do not claim a custom AAOS image is complete. The central distinction is between the stock emulator VHAL that runs today and the custom provider/SystemUI that must be integrated into the incoming AAOS source.

## 2. Assignment coverage

Walk through each row. Task 1 needs a custom image and a real launcher/SystemUI replacement. Task 2 has source and a corrected permission, but no reboot proof. Task 3 has a C++ property provider, not yet an AIDL/HIDL Vehicle service. Task 4 reads the stock emulator service today. Task 5 now has documentation and presentation artifacts; publishing and target-specific reproduction remain pending.

## 3. System architecture

Explain that the HMI and native SystemUI are different processes and ownership boundaries. The HMI consumes CarService APIs; it does not draw the real climate dock. The boot agent is an independent system application. The native C++ provider is not connected to stock emulator VHAL, so the dashed connection is future work. On arrival of AAOS source, integrate into the target's existing Vehicle service rather than inventing a second incompatible service.

## 4. Vehicle data path

Speed arrives as meters per second, then becomes kilometers per hour. Battery level/capacity are Wh, and remaining range is meters. Reflective loading is used because the standalone public SDK does not ship android.car; the platform build can use android.car. Mention that the app has waiting/unavailable states and cleanup, but disconnect/error behavior still needs target validation. Never claim the Python simulator is the emulator VHAL backend.

## 5. Code example / reading speed

Say: We validate the speed once in the repository, convert it from meters per second to kilometers per hour, and send a clean state to the UI. If the value is invalid, it becomes unavailable instead of displaying a misleading speed. Example: 10 m/s becomes 36 km/h. This is source-level logic with structural tests and local stock-VHAL runtime verification; it is not proof of our own native backend.

What: Reject invalid speed; convert m/s to km/h; flag unavailable values.

Why: One repository boundary keeps units and validation out of drawing code.

Evidence: Example: 10 m/s -> 36 km/h. Evidence: app contract tests and stock-emulator VHAL reads; custom backend still pending.

Source: `android/vehicle-signal-monitor/VehicleSignalRepository.kt`, starting at line 182.

```kotlin
val speedMps = (rawSpeed as? Number)?.toFloat()?.takeIf {
    it.isFinite() && it >= 0f && it <= 83.333333f
}
latestSpeedKmh = speedMps?.times(3.6f)
speedUnavailable = speedMps == null
```

## 6. Live data vs simulation

Live mode reads the emulator's real CarService property path. Auto Drive simulates speed, gear, battery and power within the app; it does not write read-only vehicle speed back to VHAL. Turn/mode cycles are UI simulation. Map is a static supplied image. Camera pages use reference photographs and schematic surround elements, not physical cameras, generated photorealistic images or Android EVS.

## 7. Code example / starting at boot

Say: Android sends a boot broadcast. Our policy accepts only supported boot actions, then the receiver starts a foreground service on Android 8 and later. The receiver does not perform long-running work. The service shows a notification and returns START_STICKY. Direct boot and special-use declarations are in the manifest, but platform signing, grants and real reboot verification still need the target image. START_STICKY is a restart request, not a guarantee of persistence.

What: Accept the boot action and start the foreground boot service.

Why: Keep the receiver short; let the service own lifecycle and notification.

Evidence: Evidence: boot contract tests verify actions, service startup and permissions. Actual locked/unlocked boot remains a target acceptance test.

Source: `android/boot-system-app/BootCompletedReceiver.kt`, starting at line 11.

```kotlin
if (BootAgentPolicy.shouldStart(intent.action)) {
    val service = Intent(context, BootAgentService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(service)
```

## 8. Native SystemUI and boot

The seat overlay preserves native navigation, dock, assistant and keyguard containers. Seat areas 1/16 and 4/64 were verified on the local emulator only; incoming target IDs may differ. The generator only supports a linear Android 16 bottom bar, so it must be adapted if the supplied AAOS target is different. The boot agent receives locked and unlocked boot and starts a sticky foreground service. The special-use foreground permission has been corrected, but signing, policy and actual boot behavior are pending.

## 9. Driving display demonstration

Show Live speed before enabling Auto so the reviewer can distinguish the actual VHAL path. Demonstrate turn/mode cycling, fixed route, gear controls, remaining range and estimated arrival charge. Open Cameras and return without resetting the trip. Explain that the map marker follows the photographed segment but is not GPS tracking. Camera replacement is an open visual enhancement, not an assignment blocker.

## 10. Energy estimation

Give a numerical example: 80% of a 100 kWh pack is 80 kWh available. For 200 km at 50 km/h and 10 kW average power, travel takes 4 hours and uses 40 kWh, leaving 40%. Actual app simulation assumes an 88.5 kWh pack. Missing/low-speed samples wait instead of showing a misleading number. ETA separately uses 90/98/105 km/h cruise assumptions and is not a traffic prediction.

## 11. Code example / arrival battery

Say: First estimate energy needed from average power and remaining travel time. Then subtract that energy from the currently available battery energy. Clamp the displayed result to 0-100 percent, and separately report whether charging is required. The function has no Android dependencies, so JVM tests can execute the calculation directly. Explain the 80-percent / 100-kWh / 200-km example: at 50 km/h and 10 kW, arrival charge is 40 percent. The calculation is a simulation estimate, not measured traction-energy prediction.

What: Subtract expected trip energy from current battery energy.

Why: No Android dependencies: fast JVM tests and a clear charging warning.

Evidence: Proof: TripEnergyEstimatorTest estimates 40% arrival; checks insufficient energy, invalid input and arrival at destination (4 JVM tests).

Source: `android/vehicle-signal-monitor/TripEnergyEstimator.kt`, starting at line 17.

```kotlin
val requiredEnergyKWh = averagePowerKw * (remainingDistanceKm / averageSpeedKmh)
val availableEnergyKWh = capacityKWh * batteryPercent / 100f
if (!requiredEnergyKWh.isFinite()) return null
return Arrival(
    ((availableEnergyKWh - requiredEnergyKWh) / capacityKWh * 100f).coerceIn(0f, 100f),
    requiredEnergyKWh > availableEnergyKWh,
```

## 12. Build, run and test

Run these commands from the repository root. Android Studio JDK and Android SDK must be configured. The Python tests include many structural contracts; they are not equivalent to native platform integration tests. JVM tests execute the pure arrival calculation. After incoming AAOS integration, add image-build and reboot/VHAL smoke tests. Avoid calling a placeholder target command a verified platform build.

## 13. AAOS integration handoff

Request the source checkout or exact repo manifest/branch, product/lunch target, host Linux environment, signing policy and bootable image configuration. A zip of built images is not the same as modifiable source. Identify AIDL vs HIDL, SystemUI layout/version and VHAL area IDs before adapting. The output of integration must be a reproducibly bootable custom image, not merely an APK installed onto a stock emulator.

## 14. Risks and next decisions

Prioritize platform integration over camera polish. Recheck boot foreground policy on the actual API level. Replace reflection with direct car APIs only if the target build supports it without breaking the standalone build. Keep the UI simulator separate from the real native data path. Obtain rights for supplied visual assets before making the repository public. New camera images are blocked on a generation service or high-resolution source frames.
