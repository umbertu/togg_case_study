"""Local vehicle-signal simulator used to exercise VHAL property behavior."""

import math
from dataclasses import dataclass
from threading import Lock
from typing import Callable


VEHICLE_SPEED_PROPERTY = 0x11600207
MAXIMUM_SPEED_KMH = 300.0


@dataclass(frozen=True)
class VehicleProperty:
    property_id: int
    value: float
    status: str = "available"


class VehicleSimulator:
    def __init__(self, speed_kmh: float = 0.0) -> None:
        self._validate_speed(speed_kmh)
        self._lock = Lock()
        self._speed = float(speed_kmh)
        self._listeners: list[Callable[[VehicleProperty], None]] = []

    def subscribe(self, listener: Callable[[VehicleProperty], None]) -> Callable[[], None]:
        with self._lock:
            self._listeners.append(listener)

        def unsubscribe() -> None:
            with self._lock:
                if listener in self._listeners:
                    self._listeners.remove(listener)

        return unsubscribe

    @staticmethod
    def _validate_speed(speed_kmh: float) -> None:
        if not math.isfinite(speed_kmh):
            raise ValueError("Speed must be a finite number")
        if speed_kmh < 0:
            raise ValueError("Speed cannot be negative")
        if speed_kmh > MAXIMUM_SPEED_KMH:
            raise ValueError("Speed exceeds the simulated vehicle limit")

    def set_speed(self, speed_kmh: float) -> VehicleProperty:
        self._validate_speed(speed_kmh)

        with self._lock:
            self._speed = float(speed_kmh)
            property_value = VehicleProperty(VEHICLE_SPEED_PROPERTY, self._speed)
            listeners = tuple(self._listeners)

        for listener in listeners:
            listener(property_value)
        return property_value

    def snapshot(self) -> VehicleProperty:
        with self._lock:
            return VehicleProperty(VEHICLE_SPEED_PROPERTY, self._speed)

    def stop(self) -> VehicleProperty:
        return self.set_speed(0.0)


@dataclass(frozen=True)
class EVState:
    speed_kmh: float
    capacity_kwh: float
    energy_kwh: float
    consumption_kwh_per_100km: float
    distance_km: float
    elapsed_seconds: float
    auxiliary_power_kw: float = 0.8

    @property
    def power_kw(self) -> float:
        if self.energy_kwh <= 0:
            return 0.0
        return cruise_power_kw(self.speed_kmh, self.consumption_kwh_per_100km, self.auxiliary_power_kw)

    @property
    def current_consumption(self) -> float | None:
        return self.power_kw / self.speed_kmh * 100 if self.speed_kmh > 2 else None

    @property
    def battery_percent(self) -> float:
        return self.energy_kwh / self.capacity_kwh * 100.0

    @property
    def range_km(self) -> float:
        forecast_speed = self.speed_kmh if self.speed_kmh > 2 else 90.0
        consumption = cruise_power_kw(
            forecast_speed, self.consumption_kwh_per_100km, self.auxiliary_power_kw
        ) / forecast_speed * 100.0
        return self.energy_kwh / consumption * 100.0

    @property
    def gear(self) -> str:
        return "D" if self.speed_kmh > 0 else "P"


class EVSimulator:
    def __init__(
        self,
        capacity_kwh: float = 88.5,
        battery_percent: float = 100.0,
        consumption_kwh_per_100km: float = 20.0,
        idle_power_kw: float = 0.8,
    ) -> None:
        self._validate_range(capacity_kwh, 1, 250, "Battery capacity")
        self._validate_range(battery_percent, 0, 100, "Battery percentage")
        self._validate_range(consumption_kwh_per_100km, 1, 100, "Consumption")
        self._validate_range(idle_power_kw, 0, 20, "Idle power")
        self._speed = VehicleSimulator()
        self._capacity_kwh = float(capacity_kwh)
        self._energy_kwh = capacity_kwh * battery_percent / 100.0
        self._consumption = float(consumption_kwh_per_100km)
        self._idle_power_kw = float(idle_power_kw)
        self._distance_km = 0.0
        self._elapsed_seconds = 0.0

    @staticmethod
    def _validate_range(value: float, minimum: float, maximum: float, name: str) -> None:
        if not math.isfinite(value) or not minimum <= value <= maximum:
            raise ValueError(f"{name} must be finite and between {minimum} and {maximum}")

    def set_speed(self, speed_kmh: float) -> EVState:
        if self._energy_kwh <= 0 and speed_kmh > 0:
            raise ValueError("An empty battery cannot supply driving energy")
        self._speed.set_speed(speed_kmh)
        return self.snapshot()

    def advance(self, seconds: float) -> EVState:
        self._validate_range(seconds, 0, 86400, "Step duration")
        distance = self._speed.snapshot().value * seconds / 3600.0
        requested_energy = self.snapshot().power_kw * seconds / 3600.0
        fraction = min(1.0, self._energy_kwh / requested_energy) if requested_energy else 1.0
        self._distance_km += distance * fraction
        self._energy_kwh = max(0.0, self._energy_kwh - requested_energy)
        self._elapsed_seconds += seconds
        if self._energy_kwh == 0:
            self._speed.stop()
        return self.snapshot()

    def snapshot(self) -> EVState:
        return EVState(
            speed_kmh=self._speed.snapshot().value,
            capacity_kwh=self._capacity_kwh,
            energy_kwh=self._energy_kwh,
            consumption_kwh_per_100km=self._consumption,
            distance_km=self._distance_km,
            elapsed_seconds=self._elapsed_seconds,
            auxiliary_power_kw=self._idle_power_kw,
        )


def cruise_power_kw(speed_kmh: float, reference_consumption: float = 20, auxiliary_kw: float = 0.8) -> float:
    VehicleSimulator._validate_speed(speed_kmh)
    EVSimulator._validate_range(reference_consumption, 1, 100, "Reference consumption")
    EVSimulator._validate_range(auxiliary_kw, 0, 20, "Auxiliary power")
    driving_consumption = reference_consumption * (0.4 + 0.6 * (speed_kmh / 90.0) ** 2)
    return auxiliary_kw + driving_consumption * speed_kmh / 100.0


def automatic_speed_at(seconds: float) -> float:
    if not math.isfinite(seconds) or seconds < 0:
        raise ValueError("Profile time must be finite and nonnegative")
    phase = seconds % 60.0
    points = ((0, 0), (10, 30), (25, 70), (40, 45), (55, 0), (60, 0))
    for (start, start_speed), (end, end_speed) in zip(points, points[1:]):
        if start <= phase <= end:
            return start_speed + (end_speed - start_speed) * (phase - start) / (end - start)
    return 0.0
