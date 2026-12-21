# Coupled Live-VHAL EV Simulator

## Speed-Dependent Energy Model

The current source/app update replaces the former constant-consumption
fixture and separate dashboard formula with one cruise road-load model:

$$
P(v) = P_{aux} + \frac{v}{100}c_{90}
\left(0.4 + 0.6\left(\frac{v}{90}\right)^2\right)
$$

Speed is km/h and power kW. The configurable road-load value is referenced to
90 km/h, excluding auxiliary power. This represents a simple rolling plus
aerodynamic load, not calibrated production physics or an acceleration/regen
model. Both simulator discharge and speed-based range use this power curve.
The simulator publishes `EV_BATTERY_INSTANTANEOUS_CHARGE_RATE` (`0x1160030C`) in
**milliwatts**, negative for discharge, as specified by the target AIDL definition.
The app reads that live power and the actual pack capacity; it falls back to
the same cruise curve only when live power is unavailable.

Current consumption is `100 * power / speed`, undefined at standstill. Average
consumption is net integrated trip energy divided by integrated trip distance,
using trapezoidal samples, and appears after 100 m. It intentionally changes
more slowly than the current value and includes energy spent while idling.
Arrival battery now works in LIVE mode and projects the remaining route at the
current cruise speed (or a planned cruise fallback while stopped), not the
historical average. It is an estimate, not guaranteed arrival charge.

Matched emulator checks at 80% of the target's 150 kWh pack and the same route:

| Speed | Live power | App current consumption | App arrival charge |
| --- | --- | --- | --- |
| 60 km/h | 8.8 kW | 14.7 kWh/100 km | 36.7% |
| 160 km/h | 74.28 kW | 46.4 kWh/100 km | 0%, charging required |

After sustained high speed, reducing to 60 changed current consumption to 14.7
while the historical trip average remained 44.1, rather than snapping to the
current reading. Verified records:

- [60 km/h VHAL/model readback](evidence/energy-forecast/speed-60.json) and [app screen](evidence/energy-forecast/speed-60.png)
- [160 km/h VHAL/model readback](evidence/energy-forecast/speed-160.json) and [app screen](evidence/energy-forecast/speed-160.png)
- [Asserted low/high-speed comparison](evidence/energy-forecast/speed-comparison.json)
- [Actual app average transitions](evidence/energy-forecast/average-transitions.json)

These changes were tested as a platform-signed app update. The older evidence
later in this document records the constant-consumption simulator version and
is retained as a historical checkpoint, not presented as the current formula.

This standard-library Python tool controls the Android emulator through its real
AIDL Vehicle service. It is not the dashboard's app-only DEMO animation:

```text
External EV model -> adb -> integrated VHAL -> CarService -> LIVE VHAL dashboard
```

## Interactive Controls

On this workstation, keep the integrated `emulator-5580` running and execute:

```powershell
.\.venv\Scripts\python.exe simulate_vhal.py --serial emulator-5580 --root
```

The separate control window initializes an 80% charge fixture and restarts the
monitor so its initial state is read again. It provides:

- A slider and numeric speed input, adjustable while publishing.
- Start/Pause; Pause publishes 0 km/h and Park.
- An optional repeating 60-second acceleration/deceleration profile.
- Initial charge and configured consumption, applied with Initialize/Reset.
- A 1-60x model clock for accelerated discharge demonstrations.
- A live energy, charge, remaining range and distance readout.

Moving the speed control selects manual mode and starts publication. Selecting
the automatic profile and Start drives the repeatable speed curve. Closing the
window attempts to stop at Park/0; transport errors are reported rather than
silently treated as successful shutdown. Do not run competing signal injectors.

Python must include Tk; the tested Windows Python installation has Tk 8.6.
No additional pip GUI dependency is needed. `--adb` can select an explicit ADB
executable; otherwise the tool checks PATH and the local Android SDK location.

## Static Capacity and Consistent Dynamic Signals

Pack capacity is a static vehicle property. The publisher reads the target's
configured capacity and does not rewrite it while CarService is running.
An optional `--capacity-kwh` is an expected-value check, not a way to override
that metadata. A mismatch is refused before publication. Changing the actual
pack specification belongs in the VHAL source configuration and image build.

On the tested image the pack is 150 kWh. At 80%, initialization publishes
120 kWh. Current range depends on forecast speed and road load; at rest it uses
a 90 km/h cruise assumption. With a road-load reference of 20 and 0.8 kW auxiliary
load, initial range is about 574 km, not the former fixed 600 km fixture. This fixes
the old independent 100%/50 km test defaults without falsifying the app display.
The smaller 88.5 kWh examples in unit tests verify the model independently; they
do not claim that the emulator is configured as that production vehicle.

For each elapsed model step:

$$
\Delta d = v\Delta t/3600,\qquad
\Delta E = P(v)\Delta t/3600
$$

$$
SOC = 100E/C,\qquad R = E\,v_{forecast}/P(v_{forecast})
$$

Here speed is km/h, time seconds, energy kWh, distance/range km and consumption
kWh/100 km. At empty energy the model stops and does not add unpowered distance.
The fixture uses speed-dependent cruise consumption plus idle load; it does not model
terrain, temperature, regeneration, charging or calibrated production physics.

| VHAL property | Unit | Behaviour |
| --- | --- | --- |
| `INFO_EV_BATTERY_CAPACITY` (`0x11600106`) | Wh | Read-only target capacity |
| `EV_BATTERY_LEVEL` (`0x11600309`) | Wh | Coupled remaining energy |
| `RANGE_REMAINING` (`0x11600308`) | m | Derived from energy and consumption |
| `EV_BATTERY_INSTANTANEOUS_CHARGE_RATE` (`0x1160030C`) | mW | Negative modeled discharge power |
| `PERF_VEHICLE_SPEED` (`0x11600207`) | m/s | User/profile speed through project provider |
| `GEAR_SELECTION` (`0x11400400`) | enum | D while moving, P when stopped |

The publisher requires an explicit emulator serial, verifies emulator identity
before root, checks native command acknowledgements and surfaces disconnects.
Updates are per-property test writes, not an atomic multi-property transaction.

## Driving Restrictions and Display Inspection

The normal simulator publishes Drive when moving. AAOS may therefore hide this
non-driving-optimized monitor behind its driving restriction screen. That is
expected; the tool does not disable UX restrictions or change app certification.

For an isolated screen-only fixture, explicitly enable the window's
**Synthetic P gear (display inspection only)** checkbox, or use
`--display-inspection`. The model retains its normal gear in reports while the
published gear is forced to P. This is intentionally not a realistic moving
vehicle state and must not be used as driving-safety evidence.

Keep the Android dashboard in **LIVE VHAL**, not DEMO. Its top toolbar now makes
Cameras, ECO/NORMAL/SPORT and LIVE/DEMO visible below the native status bar.
Yellow indicators alternate sides every ten seconds and blink at 500 ms.
Camera Back controls also remain below the status bar.

The dashboard's trip/route integration still uses Android wall-clock time.
Accelerating the external model clock does not advance Android time or turn
the illustrative map/camera assets into real sensors. Instantaneous power is
now shared through VHAL. At standstill, the app displays `--` instead of
dividing by an artificial 1 km/h and reporting a misleading 120 kWh/100 km.

## Reproducible Runs and Published Proof

Headless mode initializes a new fixture for each invocation; use the window for
continuous manual control. This labelled one-hour model step was verified:

```powershell
.\.venv\Scripts\python.exe simulate_vhal.py --serial emulator-5580 --headless --battery-percent 80 --consumption 20 --speed 60 --advance-seconds 3600 --display-inspection --report evidence/vhal-simulator/hour.json
```

In the earlier recorded constant-consumption version, it travels 60 model km and consumes 12.8 kWh including
idle load, and publishes 107.2 kWh, 71.4667% and 536 km. The actual Android app
accessibility state was `Vehicle speed 60 kilometers per hour, gear P`.

An automatic recorded GUI run can be reproduced with:

```powershell
.\.venv\Scripts\python.exe simulate_vhal.py --serial emulator-5580 --root --auto-profile --time-scale 3 --run-for-seconds 28 --display-inspection --report evidence/vhal-simulator/auto.json
```

Reports contain the model, explicit inspection flag, actual native readback and
up to 3600 GUI history samples. Saved evidence:

- [Coherent initial VHAL state](evidence/vhal-simulator/initial-state.json)
- [Actual app at 80% and 600 km, with standstill consumption](evidence/vhal-simulator/parked-80.png)
- [Real slider callbacks: 60, 30 and 0 km/h](evidence/vhal-simulator/manual-controls.json)
- [App receiving external slider speed](evidence/vhal-simulator/manual-speed-60.png)
- [Automatic acceleration, deceleration and discharge history](evidence/vhal-simulator/automatic-profile.json)
- [One-hour model and native VHAL readback](evidence/vhal-simulator/virtual-hour.json)
- [App displaying 60 km/h, 71% and 536 km](evidence/vhal-simulator/virtual-hour.png)
- [Working camera navigation](evidence/vhal-simulator/camera-controls.png)
- [Observed yellow blink/side-switch timing](evidence/vhal-simulator/signal-timing.json)

These UI changes were compiled as a platform-signed app and installed as an
update on the test emulator. The archived full-system image hash in
[AAOS_ACCEPTANCE.md](AAOS_ACCEPTANCE.md) still identifies the earlier base
acceptance image; it has not been regenerated for this app/simulator follow-up.

## Verification

The current classified Python suite has 105 cases: 46 behavioral unit, 15
component integration and 44 contract checks. Separate runs pass 12 JVM energy
units and 6 compiled C++ provider units. The monitor build and signed AOSP app
build also pass. See [TESTING.md](TESTING.md) for precise coverage, category
commands and limits. Recorded manual/automatic device runs and saved evidence
checks are not counted as automated e2e tests.