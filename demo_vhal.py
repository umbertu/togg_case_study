"""Run the local VHAL vehicle-speed simulator."""

import argparse
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "platform"))

from vhal.vehicle_simulator import VehicleSimulator


def main() -> None:
    parser = argparse.ArgumentParser(description="Run a local vehicle speed property simulation")
    parser.add_argument("--speed", type=float, default=42.5, help="Initial speed in km/h")
    args = parser.parse_args()

    simulator = VehicleSimulator(args.speed)
    updates: list[dict[str, object]] = []

    def record(property_value) -> None:
        updates.append({
            "propertyId": hex(property_value.property_id),
            "speedKmh": property_value.value,
            "status": property_value.status,
        })

    unsubscribe = simulator.subscribe(record)
    try:
        simulator.set_speed(args.speed)
        print(json.dumps(updates[-1], indent=2))
    finally:
        unsubscribe()
        simulator.stop()


if __name__ == "__main__":
    main()
