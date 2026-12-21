# TruX SystemUI

This directory contains the native Android 16 seat integration and a historical
standalone scaffold. Only the native integration is used in the tested product;
the scaffold is not a replacement for full AOSP SystemUI.

A production replacement should preserve status bar, notifications, volume, keyguard, projection, HVAC, navigation, and system-dialog behavior. Use a fork or overlay of `frameworks/base/packages/SystemUI`, not a separate dialog app, for full platform integration.

## AOSP integration

1. Locate the target's existing native CarSystemUI source and trusted overlays.
2. Generate/adapt the seat resources into that native module, not the scaffold activity.
3. Include the target-compatible resource overlay in the product configuration.
4. Rebuild native CarSystemUI and the full image using the target signing policy.
5. Reboot and verify native HVAC, notifications, keyguard and navigation behavior.

## Running UI prototype

The monitor app draws only the driving display and its background map. Climate
and seat heating belong to native CarSystemUI, not to the monitor activity.
The scaffold activity is not a SystemUI implementation and must not override
the real SystemUI package; that unsafe build override has been removed.

## Native seat controls

`integrate_seat_controls.py` generates a build-time resource overlay from the
target's existing Android 16 linear `car_bottom_system_bar.xml`. It preserves
navigation, dock, assistant, keyguard/occlusion containers and temperature
controllers, then inserts native `SeatTemperatureLevelButton` views beside
the temperature controls. It refuses other layout structures and duplicate
seat controls rather than silently replacing the target hierarchy.

Run from your AAOS source root, with this repository available at `$TRUX_REPO`:

```bash
python3 "$TRUX_REPO/android/custom-systemui/integrate_seat_controls.py" \
	--source packages/apps/Car/SystemUI/res/layout/car_bottom_system_bar.xml \
	--output vendor/trux/overlay/packages/apps/Car/SystemUI/res/layout/car_bottom_system_bar.xml
```

Use the product-specific source layout if it overrides this base resource.
Include `SystemUIOverlay.mk` in the target product makefile, then rebuild:

```bash
source build/envsetup.sh
lunch <your-aaos-target>
m CarSystemUI
m
```

Flash/run the resulting image using the target's normal image workflow. A
regular `adb install` of the scaffold cannot replace platform-signed SystemUI.
If the target enforces RRO conversion, integrate the generated resource into
the target's existing trusted SystemUI overlay or source resource tree.

Each side has Front and Rear controls: driver side binds seat areas 1 and 16;
passenger side binds 4 and 64. These were confirmed on the running emulator's
`HVAC_SEAT_TEMPERATURE` configuration, with supported heating levels 0-2.
The native widget writes VHAL through SystemUI's HvacController and updates
from property callbacks, not app preferences. Confirm those areas and that
HvacController registers the added HvacView descendants on your target before
shipping. The generated overlay is built into the tested product. Android 16
requires `TruXSeatControlsView` and `TruXSeatControlsController` in native
SystemUI's `src/com/android/systemui/car/hvac` directory, plus the Dagger factory
binding in `docs/aosp16-systemui-seat-controller.patch`. The controller registers
and unregisters descendant HVAC views as the system bar attaches and detaches.
Without this lifecycle connection, the widgets render no initial icon and do
not receive a property setter. All four native taps were verified against VHAL.

```text
adb shell cmd car_service get-carpropertyconfig HVAC_SEAT_TEMPERATURE
adb shell cmd car_service get-property-value HVAC_SEAT_TEMPERATURE 1
adb shell cmd car_service get-property-value HVAC_SEAT_TEMPERATURE 16
```

Verify the buttons remain present after leaving the monitor app, cycle levels
through taps, and confirm VHAL changes and callback-driven icons. Native
Celsius units remain configured via `HVAC_TEMPERATURE_DISPLAY_UNITS` value 48.

## Runtime verification

```text
adb shell dumpsys activity activities | grep SystemUI
adb logcat -d -b system -s SystemUI:* AndroidRuntime:E
```
