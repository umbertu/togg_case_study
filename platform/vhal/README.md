# VHAL Integration

The reference integration models `VEHICLE_SPEED` as a floating-point Android vehicle property.

## Property

- Name: `VEHICLE_SPEED`
- ID: `0x11600207`
- Unit: m/s at the VHAL boundary; the demo and app convert it to km/h
- Valid range: `0.0` to `83.333333 m/s` (0 to 300 km/h)
- Area: global
- Access: read

## VHAL flow

1. A native provider maps ECU/CAN/SOME/IP speed data to `VEHICLE_SPEED`.
2. The provider publishes changes through `IVehicle.hal` callbacks.
3. Android owns the property through `CarPropertyManager`.
4. `VehicleSignalRepository` subscribes and normalizes updates.
5. The app displays current speed and unavailable/error states.

## Reference native provider

- `VehiclePropertyMap.h` defines the property ID, m/s range, and km/h conversion.
- `VehiclePropertyProvider.h/.cpp` provide a thread-safe sample provider with subscription callbacks.

The sample provider demonstrates provider ownership and validation. A real target must adapt it to `IVehicle.hal` and vendor transport APIs.

## Target adapter implementation

`VehicleHalAdapter` exposes `readVehicleSpeed()` and `publishTo()` over a
small target-neutral status type. `VehiclePropertyProvider` owns validation,
thread-safe state and subscriber callbacks. `Android.bp` builds the adapter as
`libTruXVehiclePropertyProvider` for a vendor or target module.

This is provider preparation, not a complete HIDL/AIDL Vehicle service binding.
The target source must connect it to `IVehicle.hal` or Android 16's AIDL Vehicle
service, register the property in product/vehicle configuration, declare VINTF
and add SELinux allow rules. The target keeps the final ownership decision.

## AOSP integration points

- Add the native provider and manifest to `device/<vendor>/<target>/vehicle/`.
- Register the provider in `vehicle/Android.bp` or Makefile.
- Add package and SELinux labels under `sepolicy/`.
- Declare `android.car.permission.CAR_SPEED` for applications that need the property.
- Keep vendor property IDs in `VehiclePropertyIds` or a vendor extension range.

The supplied Python simulator is for local validation only.
