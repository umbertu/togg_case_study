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
