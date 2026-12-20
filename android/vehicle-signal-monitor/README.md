# Vehicle Signal Monitor

A basic Android Automotive app that subscribes to `VEHICLE_SPEED` and displays its current speed or an unavailable state.

## Property

- Property ID: `0x11600207`
- Android permission: `android.car.permission.CAR_SPEED`
- Subscription: `CarPropertyManager.SENSOR_RATE_ONCHANGE`
- VHAL unit: m/s; the app converts it to km/h for display

## AOSP placement

Place the module under:

```text
packages/apps/TruXVehicleMonitor
```

Add it to `PRODUCT_PACKAGES`, grant platform or automotive permissions as required by the target, and install it into the AAOS image or as a privileged/system app.

## Build in AOSP

```text
source build/envsetup.sh
lunch <aaos-target>-<build-variant>
m TruXVehicleMonitor
```

The module uses `android.car` and the platform certificate declaration. Adjust signing only if the target policy requires a different key.

## Build with Android Studio or Gradle

The standalone Gradle build uses the Android SDK and Android Studio's bundled JDK. From this directory:

```powershell
.\gradlew.bat assembleDebug
```

Install and launch on a connected Android Automotive emulator:

```powershell
.\gradlew.bat installDebug
adb shell am start -n com.togg.trux.vehicle/.MainActivity
```

The car service is loaded at runtime, so the app also builds with the public Android SDK. On a non-AAOS device, or if the vehicle property is unavailable, the app reports that vehicle speed is unavailable. The AOSP `Android.bp` target remains available for platform builds.

## Dashboard simulation

On the emulator, Auto Drive alternates left/right turn indicators and cycles
Normal -> Power -> Eco -> Normal every 10 seconds. The route stays fixed from
Kadikoy, Istanbul to Cankaya, Ankara unless Swap is explicitly pressed.
Manual modes and turn indicators remain available; the next timed step overrides
them. Live mode does not simulate these controls.

The navigation view is an offline, illustrative coastal map with roads, parks,
district labels and an animated route marker. It is not geographically accurate
or a navigation service; trip distance and duration remain estimates. Google
Maps, its API key configuration and its SDK dependency have been removed.
The map fills the background behind the centered instruments, not a separate
screen or panel. A dark scrim and opaque metric backings keep readings legible.
Panel/gauge backings are now translucent. Map roads are painted below the sea
layer, and the vehicle marker follows cumulative travelled distance, not a
rapid looping animation. Coastline and roads remain illustrative, not real
surveyed/map-service data.

## Arrival Battery and Cameras

After 10 seconds of usable simulation samples, arrival energy is calculated as
`averagePowerKw * remainingDistanceKm / averageSpeedKmh`. This is subtracted from
current battery energy using the simulated 88.5 kWh pack and converted back to
percent. Negative results display 0% and CHARGING REQUIRED. Missing/low-speed
samples show a waiting state; Live mode does not assume a real pack capacity.
The displayed trip duration uses an intercity cruise-speed assumption of
90/98/105 km/h for Eco/Normal/Power, independently of the low-speed simulation
cycle. The initial illustrated 436 km trip is therefore approximately 4-5 hours,
not a live traffic/routing prediction. Arrival battery retains its separate
observed-average-power/speed calculation and is not adjusted to match this ETA.

CAMERA opens a separate view with Front, Rear and Side selections and a Back
button; Android Back returns to the main display without resetting the trip.
These are rendered simulated scenes, not physical camera feeds or EVS.

## Supplied Image Assets

The driving background uses the complete supplied Google Maps screenshot in
a perspective overview, avoiding the crop from the former 62-degree rotation.
A visible VEHICLE marker sits on the photographed blue road segment and follows
its projected heading; it is not
a GPS marker or a continuously moving map. It is a static photograph, not
live maps, traffic or navigation. The fallback illustrative map remains available
if an asset cannot load. Panels have stronger translucent backings and square
borders for readable instruments over the photograph.

CAMERAS uses cropped camera-reference photographs for Front, Rear and Side,
with a tappable upper-right 360-degree photographic surround illustration.
The T10X photo has a gentle animated tilt and orbit indicator; the overhead
vehicle is a schematic blue silhouette, not a generated 3D T10X or calibrated
bird's-eye camera stitch. The supplied Togg logo is shown in the headers with
its background removed. All images are bundled in `src/main/assets` for offline
use. Confirm rights to redistribute supplied photos/screenshots before publishing.

The mode selector replaces the redundant app clock between the turn indicators;
the platform clock remains visible. Gear segments have explicit dividers and
speed buttons sit below the gauge with a separate gap before the power readings.
The battery panel has a charge-filled battery/lightning symbol and colored top
edge. The larger route ETA stays distinct from the Swap button.
The current camera screenshots remain low-resolution references. New
photorealistic image generation is not available in this environment; replacing
them requires new high-resolution frames or an image-generation service.

```powershell
.\gradlew.bat testDebugUnitTest
```

## Native climate bar

The app does not draw climate or seat-heater controls and does not hide the
platform bars. These controls belong to native CarSystemUI. The sibling
`custom-systemui` module provides a tested generator for a build-time native
bottom-bar overlay that inserts front/rear seat controls beside the existing
temperature adjusters. That overlay requires a target AAOS source build and
has not been deployed on the running emulator.

The native emulator dock also supports Celsius through its display-unit VHAL
property. This was set and verified locally using:

```text
adb shell cmd car_service set-property-value HVAC_TEMPERATURE_DISPLAY_UNITS 0 48
adb shell cmd car_service get-property-value HVAC_TEMPERATURE_DISPLAY_UNITS
```

This native emulator setting may need to be reapplied after an emulator reset.

A production SystemUI change must be integrated into the target CarSystemUI
source or resource overlays and rebuilt into the AAOS image; see the sibling
`custom-systemui` module for that integration boundary.

## Runtime checks

```text
adb install -r TruXVehicleMonitor.apk
adb shell am start -n com.togg.trux.vehicle/.MainActivity
adb shell dumpsys package com.togg.trux.vehicle
adb logcat -d -s CarPropertyManager:* AndroidRuntime:E
```

Send a VHAL property update or use the target emulator/VHAL controls, then confirm the UI changes from waiting to `Vehicle speed: ... km/h`.

For a property error, confirm the UI changes to `Vehicle speed unavailable`.
