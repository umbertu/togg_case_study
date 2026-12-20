# Implementation Plan

## Scope

This repository is a runnable reference implementation for the AOSP/AAOS case study. It provides:

1. A custom launcher and SystemUI integration blueprint.
2. A boot-time system app receiver and foreground service contract.
3. A VHAL vehicle-property model and a Python vehicle simulator.
4. Kotlin/Android application source for consuming VHAL vehicle speed.
5. Unit tests and documentation for rebuild, run, and validation.

A complete AOSP checkout is not included because it was not provided. The Android modules are suitable for placement in an AOSP source tree or conversion to a Gradle project with the Android Automotive SDK.

## Platform flow

```text
Vehicle CAN/ECU
  -> VHAL native property provider
  -> CarPropertyManager / AIDL
  -> VehicleSignalRepository
  -> Kotlin ViewModel
  -> Vehicle Signal Monitor UI
```

## Milestones

- [x] M1: Define VEHICLE_SPEED property and simulator behavior.
- [ ] M2: Connect the native C++ provider and `VehicleHalAdapter` to the target Vehicle service and validate reads through CarService.
- [ ] M3: Package the boot agent as a privileged platform app in the target image, satisfy foreground-service policy, and verify reboot/direct boot.
- [ ] M4: Replace HOME with the custom launcher and integrate native SystemUI overlays in a rebuilt AAOS image.
- [x] M5: Implement and validate the Android vehicle-speed app.
- [ ] M6: Complete target-specific reproducible image build/run/tests and publish submission evidence.

Source contracts and local simulations for M2-M4 exist, but do not prove platform
completion. The vehicle app is locally runnable, with stable illustrative route
progress, simulated cameras and tested arrival-energy math. AAOS work resumes
when the source checkout is available. See the README Assignment Status table
for the remaining acceptance gates for all five assignment requirements.

## Assumptions and boundaries

- Property ID `VEHICLE_SPEED` (`0x11600207`) is represented as a float in m/s or km/h by the Android property adapter.
- The demo uses a signed-in vehicle bus provider abstraction; real ECUs require CAN/SOME/IP-specific mapping.
- Launcher and SystemUI replacements require resource overlays and Android.bp modules in a real AOSP checkout.
- The Python simulator proves the end-to-end property behavior locally; it is not a replacement for a real HAL provider.
