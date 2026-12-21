# TruX AAOS Interface Gallery

These twelve screenshots were supplied by the project author and copied
unchanged into the repository. They show the user-facing interface, not a
replacement for functional acceptance. The links below distinguish visible
states from source, readback and reboot proof.

[Project overview](../README.md) | [Runtime acceptance](AAOS_ACCEPTANCE.md) |
[Simulator model](VHAL_SIMULATOR.md) | [Test classification](TESTING.md)

## Live Android Dashboard

![Android Emulator running the TruX dashboard in LIVE VHAL mode](screenshots/dashboard-live.png)

The app shows live speed, charge, range, trip consumption and arrival estimates.
The yellow turn indicators, drive-mode selector and Cameras command belong to
the dashboard; the top/bottom native bars and seat controls belong to SystemUI.
The supplied frame is a synthetic emulator fixture, with illustrative map/route
content and model-based EV estimates, not proof of calibrated real-car range.

**Requirements:** Android VHAL consumer; custom AAOS UI. Functional proof comes
from [app/readback acceptance](AAOS_ACCEPTANCE.md#runtime-evidence) and the
[speed-sensitive power/arrival checks](VHAL_SIMULATOR.md#speed-dependent-energy-model).

## External VHAL Simulator

![External Python control window publishing vehicle signals to emulator-5580](screenshots/vhal-simulator.png)

The host window publishes through real VHAL while the app stays in LIVE mode.
Its slider, automatic profile and EV-state calculations are separate from the
app-only DEMO. Pack capacity is read from static target metadata. Charge,
energy, range, speed and power are coupled by a documented simplified model.
The checked synthetic-P option is an explicit screen-inspection fixture;
normal Drive/motion still activates AAOS safety restrictions.

**Requirement:** VHAL integration consumable from Android. See
[model and native readbacks](VHAL_SIMULATOR.md), not just this control window.

## Camera Views

The camera selector opens reference-image views and highlights the selected
direction. These demonstrate navigation and rendering only: no physical camera,
live video, image stitching, parking sensor or EVS integration is claimed.

### Surround View

![Selected 360-degree reference surround view](screenshots/camera-360.png)

### Directional Views

| Front | Right |
| --- | --- |
| ![Front reference camera view](screenshots/camera-front.png) | ![Right reference camera view](screenshots/camera-right.png) |

| Rear | Left |
| --- | --- |
| ![Rear reference camera view](screenshots/camera-rear.png) | ![Left reference camera view](screenshots/camera-left.png) |

The later header layout keeps Back below the native status bar. Camera opening
and returning to the dashboard were separately exercised on the emulator.
These views are additional UI scope; live cameras were not a task requirement.

## Driving-Mode Selection

The selected mode is highlighted and changes the app's visual accent. In LIVE
mode, authoritative vehicle power still comes from VHAL; these buttons are not
proof of ECU powertrain-mode control. App-side DEMO may use mode factors.

### ECO

![ECO selected, with green dashboard accents](screenshots/mode-eco.png)

### NORMAL

![NORMAL selected, with cyan dashboard accents](screenshots/mode-normal.png)

### SPORT

![SPORT selected, with red dashboard accents](screenshots/mode-sport.png)

**Requirements:** custom user interface and readable Android consumer output.
Actual consumption, average and arrival calculations have separate behavioral
tests in [the JVM/Python suites](TESTING.md), not merely color assertions.

## Native Seat Controls

### Heating Enabled

![Native system bar showing enabled seat-heating icons](screenshots/seat-heating-on.png)

### Heating Disabled

![Native system bar showing disabled seat-heating icons](screenshots/seat-heating-off.png)

**Requirement:** native SystemUI customization. Functional path:

```text
Seat widget -> native HvacController -> CarService -> VHAL
                                          |
Seat icon <- property callback <-----------+
```

Actual taps changed `HVAC_SEAT_TEMPERATURE` (`0x1540050b`) for areas **1, 16,
4 and 64**, with native readback retained in
[seat-taps.txt](evidence/aaos/seat-taps.txt). A later spot check again observed
driver-front area 1 change from 0 to 1, then restored the previous setting.
This proves emulated property control and callback-driven UI, not physical heat.

## Requirements Without a Screenshot-Only Proof

| Requirement | Appropriate proof |
| --- | --- |
| Launcher replacement | [Actual HOME/reboot record](evidence/aaos/reboot-acceptance.json) and [launcher frame](evidence/aaos/home.png); a dashboard image alone is insufficient |
| Boot-time system app | System-partition package path, locked-boot logs, foreground service/notification state and restart after reboot; see [acceptance](AAOS_ACCEPTANCE.md) |
| Provider validation | [Invalid speed rejected](evidence/aaos/invalid-speed.txt) plus prior value retained; source strings alone are insufficient |
| Unit testing | [Compiled native/JVM and behavioral Python results](TESTING.md); screenshots are not unit tests |
| Rebuildability | [Pinned manifest and integration recipe](AAOS_SOURCE_BUILD.md); a running emulator alone is insufficient |

The latest UI, energy and test-source changes accompany this gallery. The
archived full-system ZIP remains the earlier base acceptance revision; signed
app updates and host tooling were tested separately. The submission email is
still a manual handoff and has not been sent.