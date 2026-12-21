"""Emulator-only transport for coupled EV test signals."""

import math
import os
import re
import shlex
import subprocess

from .vehicle_simulator import EVState, MAXIMUM_SPEED_KMH


VEHICLE_SERVICE = "android.hardware.automotive.vehicle.IVehicle/default"
BATTERY_CAPACITY = 0x11600106
BATTERY_LEVEL = 0x11600309
RANGE_REMAINING = 0x11600308
GEAR_SELECTION = 0x11400400
VEHICLE_SPEED = 0x11600207
BATTERY_CHARGE_RATE = 0x1160030C


class AdbVehiclePublisher:
    def __init__(self, serial: str, adb: str = "adb") -> None:
        if not re.fullmatch(r"emulator-[0-9]+", serial):
            raise ValueError("An explicit emulator serial is required; physical devices are refused")
        self.serial = serial
        self.adb = adb
        self.connected = False
        self.capacity_kwh: float | None = None

    def _adb(self, *arguments: str) -> str:
        result = subprocess.run(
            [self.adb, "-s", self.serial, *arguments],
            capture_output=True,
            encoding="utf-8",
            errors="replace",
            timeout=15,
            stdin=subprocess.DEVNULL,
            creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0,
        )
        if result.returncode:
            raise RuntimeError(f"ADB failed: {result.stderr.strip()} {result.stdout.strip()}")
        return result.stdout.strip()

    def connect(self, root: bool = False) -> None:
        self.connected = False
        emulator = self._adb("shell", "getprop", "ro.kernel.qemu")
        if emulator != "1":
            emulator = self._adb("shell", "getprop", "ro.boot.qemu")
        if emulator != "1":
            raise RuntimeError("The target is not an Android emulator")
        if root:
            self._adb("root")
            self._adb("wait-for-device")
            if self._adb("shell", "id", "-u") != "0":
                raise RuntimeError("ADB root requires an eng/userdebug emulator")
        service = self._adb("shell", "service", "check", VEHICLE_SERVICE)
        if not service.endswith(": found"):
            raise RuntimeError("The AIDL Vehicle service is not available")
        capacity = self._adb(
            "shell", "dumpsys", VEHICLE_SERVICE, "--getWithArg", hex(BATTERY_CAPACITY), "-a", "0"
        )
        match = re.search(r"floatValues:\s*\[([^,\]]+)\]", capacity)
        if match is None:
            raise RuntimeError("Cannot read the target's static battery capacity")
        self.capacity_kwh = float(match.group(1)) / 1000.0
        if not math.isfinite(self.capacity_kwh) or not 1 <= self.capacity_kwh <= 250:
            raise RuntimeError("Target battery capacity is outside the simulator's supported range")
        self.connected = True

    def initialize(self, state: EVState, display_inspection: bool = False) -> None:
        self._write(state, display_inspection)
        self._adb("shell", "am", "force-stop", "--user", "current", "com.togg.trux.vehicle")
        self._adb(
            "shell", "am", "start", "-W", "--user", "current", "-n",
            "com.togg.trux.vehicle/.MainActivity",
        )

    def publish(self, state: EVState, display_inspection: bool = False) -> None:
        self._write(state, display_inspection)

    def readback(self) -> str:
        if not self.connected:
            raise RuntimeError("Connect to the emulator first")
        return self._adb(
            "shell", "dumpsys", VEHICLE_SERVICE, "--get",
            *(hex(property_id) for property_id in (
                BATTERY_CAPACITY, BATTERY_LEVEL, RANGE_REMAINING, BATTERY_CHARGE_RATE,
                VEHICLE_SPEED, GEAR_SELECTION,
            )),
        )

    def _write(self, state: EVState, display_inspection: bool) -> None:
        if not self.connected:
            raise RuntimeError("Connect to the emulator first")
        limits = (
            (state.speed_kmh, 0, MAXIMUM_SPEED_KMH),
            (state.capacity_kwh, 1, 250),
            (state.energy_kwh, 0, state.capacity_kwh),
            (state.consumption_kwh_per_100km, 1, 100),
            (state.auxiliary_power_kw, 0, 20),
        )
        if any(not math.isfinite(value) or not minimum <= value <= maximum
               for value, minimum, maximum in limits):
            raise ValueError("Invalid EV state; nothing was published")
        if not math.isclose(state.capacity_kwh, self.capacity_kwh or 0, rel_tol=1e-5):
            raise ValueError("Battery capacity is static; use the target's configured capacity")
        properties = [
            (BATTERY_LEVEL, "-f", state.energy_kwh * 1000),
            (RANGE_REMAINING, "-f", state.range_km * 1000),
            (BATTERY_CHARGE_RATE, "-f", -state.power_kw * 1_000_000),
            (GEAR_SELECTION, "-i", 4 if display_inspection or state.gear == "P" else 8),
            (VEHICLE_SPEED, "-f", state.speed_kmh / 3.6),
        ]
        commands = [
            shlex.join([
                "dumpsys", VEHICLE_SERVICE, "--set", hex(property_id),
                "-a", "0", value_type, format(value, ".9g"),
            ])
            for property_id, value_type, value in properties
        ]
        output = self._adb("shell", "; ".join(commands))
        if len(re.findall(r"(?m)^Set property:", output)) != len(properties):
            raise RuntimeError(f"VHAL rejected one or more signals: {output}")