"""Control a coupled EV fixture through the emulator's real AIDL VHAL."""

import argparse
import json
import math
import os
import shutil
import sys
import time
from dataclasses import asdict
from collections import deque
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent / "platform"))

from vhal.adb_simulator import AdbVehiclePublisher
from vhal.vehicle_simulator import EVSimulator, automatic_speed_at


def simulator_from_args(args, capacity_kwh=88.5):
    if not math.isfinite(args.time_scale) or not 1 <= args.time_scale <= 60:
        raise ValueError("Time scale must be between 1 and 60")
    duration = getattr(args, "run_for_seconds", None)
    if duration is not None and (not math.isfinite(duration) or not 1 <= duration <= 3600):
        raise ValueError("Recorded run duration must be between 1 and 3600 seconds")
    capacity = args.capacity_kwh if args.capacity_kwh is not None else capacity_kwh
    return EVSimulator(capacity, args.battery_percent, args.consumption, args.idle_power_kw)


def state_record(state):
    return {**asdict(state), "battery_percent": state.battery_percent,
            "range_km": state.range_km, "gear": state.gear, "power_kw": state.power_kw,
            "current_consumption_kwh_per_100km": state.current_consumption}


def snapshot_report(simulator, publisher, inspection):
    return {
        "serial": publisher.serial,
        "displayInspection": inspection,
        "model": state_record(simulator.snapshot()),
        "vhalReadback": publisher.readback(),
    }


def run_window(args, publisher):
    import tkinter as tk
    from tkinter import ttk

    root = tk.Tk()
    root.title(f"TruX VHAL Simulator - {args.serial}")
    root.geometry("680x580")
    root.minsize(630, 540)
    root.option_add("*Font", "{Bahnschrift} 10")
    style = ttk.Style(root)
    if "vista" in style.theme_names():
        style.theme_use("vista")
    style.configure("Title.TLabel", font=("Bahnschrift", 16))

    model = simulator_from_args(args)
    running = False
    setting_speed = False
    last_tick = time.monotonic()
    history = deque(maxlen=3600)
    speed = tk.DoubleVar(value=0)
    automatic = tk.BooleanVar(value=False)
    inspection = tk.BooleanVar(value=args.display_inspection)
    status = tk.StringVar(value="Disconnected")
    summary = tk.StringVar()
    fields = {
        "capacity": tk.StringVar(value=str(args.capacity_kwh) if args.capacity_kwh else "Target capacity"),
        "charge": tk.StringVar(value=str(args.battery_percent)),
        "consumption": tk.StringVar(value=str(args.consumption)),
        "scale": tk.StringVar(value=str(args.time_scale)),
    }
    frame = ttk.Frame(root, padding=18)
    frame.pack(fill="both", expand=True)
    frame.columnconfigure(1, weight=1)
    ttk.Label(frame, text="VHAL Vehicle Simulator", style="Title.TLabel").grid(
        row=0, column=0, columnspan=3, sticky="w", pady=(0, 6))
    ttk.Label(frame, text=args.serial).grid(row=1, column=0, columnspan=3, sticky="w")
    ttk.Separator(frame).grid(row=2, column=0, columnspan=3, sticky="ew", pady=12)

    def render():
        state = model.snapshot()
        summary.set(
            f"Speed: {state.speed_kmh:.1f} km/h     Gear: {'P (synthetic)' if inspection.get() else state.gear}\n"
            f"Charge: {state.battery_percent:.2f}%     Energy: {state.energy_kwh:.3f} kWh\n"
            f"Range: {state.range_km:.2f} km     Distance: {state.distance_km:.3f} km\n"
            f"Power: {state.power_kw:.2f} kW     Consumption: "
            f"{f'{state.current_consumption:.2f}' if state.current_consumption is not None else '--'} kWh/100 km\n"
            f"Model time: {state.elapsed_seconds:.1f} s"
        )

    def time_scale():
        value = float(fields["scale"].get())
        if not math.isfinite(value) or not 1 <= value <= 60:
            raise ValueError("Time scale must be between 1 and 60")
        return value

    def set_speed_display(value):
        nonlocal setting_speed
        setting_speed = True
        speed.set(value)
        setting_speed = False

    def failed(error):
        nonlocal running
        running = False
        run_button.configure(text="Start")
        status.set(f"Stopped: {error}")

    def initialize():
        nonlocal model, running, last_tick
        try:
            charge = float(fields["charge"].get())
            consumption = float(fields["consumption"].get())
            EVSimulator(args.capacity_kwh or 88.5, charge, consumption, args.idle_power_kw)
            time_scale()
            if publisher.connected:
                publisher.publish(model.set_speed(0), inspection.get())
            publisher.connect(root=args.root)
            capacity = args.capacity_kwh if args.capacity_kwh is not None else publisher.capacity_kwh
            replacement = EVSimulator(capacity, charge, consumption, args.idle_power_kw)
            publisher.initialize(replacement.snapshot(), inspection.get())
            fields["capacity"].set(str(capacity))
            model = replacement
            running = getattr(args, "auto_profile", False)
            automatic.set(running)
            set_speed_display(0)
            last_tick = time.monotonic()
            run_button.configure(text="Pause" if running else "Start")
            status.set("Connected; VHAL initialized, monitor restarted")
            history.clear()
            history.append(state_record(model.snapshot()))
            render()
        except Exception as error:
            failed(error)

    def manual_speed(value):
        nonlocal running, last_tick
        if setting_speed:
            return
        try:
            if not publisher.connected:
                raise RuntimeError("Initialize VHAL first")
            now = time.monotonic()
            if running:
                model.advance(min(now - last_tick, 5.0) * time_scale())
            automatic.set(False)
            model.set_speed(float(value))
            running = True
            run_button.configure(text="Pause")
            last_tick = now
            render()
        except Exception as error:
            failed(error)

    def stop():
        nonlocal running, last_tick
        running = False
        automatic.set(False)
        set_speed_display(0)
        model.set_speed(0)
        run_button.configure(text="Start")
        last_tick = time.monotonic()
        if publisher.connected:
            publisher.publish(model.snapshot(), inspection.get())
        render()
        status.set("Paused at 0 km/h / Park")

    def toggle():
        nonlocal running, last_tick
        try:
            if running:
                stop()
            elif publisher.connected:
                running = True
                last_tick = time.monotonic()
                run_button.configure(text="Pause")
            else:
                raise RuntimeError("Initialize VHAL first")
        except Exception as error:
            failed(error)

    def tick():
        nonlocal last_tick
        try:
            now = time.monotonic()
            elapsed = min(now - last_tick, 5.0) * time_scale()
            last_tick = now
            if running and publisher.connected:
                if automatic.get() and model.snapshot().energy_kwh > 0:
                    model.set_speed(automatic_speed_at(model.snapshot().elapsed_seconds + elapsed))
                    set_speed_display(model.snapshot().speed_kmh)
                publisher.publish(model.advance(elapsed), inspection.get())
                history.append(state_record(model.snapshot()))
                status.set("Publishing coupled signals to live VHAL")
                render()
        except Exception as error:
            failed(error)
        root.after(1000, tick)

    for row, (label, key) in enumerate((
        ("Target pack capacity (kWh)", "capacity"), ("Initial charge (%)", "charge"),
        ("Road load at 90 (kWh/100 km)", "consumption"), ("Time scale (x)", "scale"),
    ), start=3):
        ttk.Label(frame, text=label).grid(row=row, column=0, sticky="w", pady=4)
        ttk.Entry(frame, textvariable=fields[key], width=16,
              state="readonly" if key == "capacity" else "normal").grid(row=row, column=1, sticky="w")
    ttk.Button(frame, text="Initialize / Reset VHAL", command=initialize).grid(
        row=7, column=0, columnspan=3, sticky="w", pady=10)
    ttk.Label(frame, text="Speed (km/h)").grid(row=8, column=0, sticky="w")
    ttk.Scale(frame, from_=0, to=160, variable=speed, command=manual_speed).grid(
        row=8, column=1, sticky="ew", padx=8)
    speed_entry = ttk.Spinbox(frame, from_=0, to=300, increment=5, width=8,
                              textvariable=speed, command=lambda: manual_speed(speed.get()))
    speed_entry.grid(row=8, column=2)
    speed_entry.bind("<Return>", lambda event: manual_speed(speed.get()))
    ttk.Checkbutton(frame, text="Automatic 60 s speed profile", variable=automatic).grid(
        row=9, column=0, columnspan=3, sticky="w", pady=6)
    ttk.Checkbutton(frame, text="Synthetic P gear (display inspection only)", variable=inspection).grid(
        row=10, column=0, columnspan=3, sticky="w")
    run_button = ttk.Button(frame, text="Start", command=toggle)
    run_button.grid(row=11, column=0, sticky="w", pady=10)
    ttk.Label(frame, textvariable=summary, justify="left").grid(
        row=12, column=0, columnspan=3, sticky="w", pady=6)
    ttk.Label(frame, textvariable=status, wraplength=620).grid(
        row=13, column=0, columnspan=3, sticky="w", pady=6)

    def close():
        try:
            stop()
            if args.report and publisher.connected:
                report = snapshot_report(model, publisher, inspection.get())
                report["history"] = list(history)
                args.report.parent.mkdir(parents=True, exist_ok=True)
                args.report.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        except Exception as error:
            print(f"Simulator shutdown: {error}", file=sys.stderr)
        root.destroy()

    root.protocol("WM_DELETE_WINDOW", close)
    render()
    root.after(50, initialize)
    root.after(1000, tick)
    if getattr(args, "run_for_seconds", None):
        root.after(int(args.run_for_seconds * 1000), close)
    root.mainloop()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Explicit emulator-NNNN serial")
    sdk_adb = Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk/platform-tools/adb.exe"
    parser.add_argument("--adb", default=shutil.which("adb") or (str(sdk_adb) if sdk_adb.is_file() else "adb"))
    parser.add_argument("--root", action="store_true")
    parser.add_argument("--capacity-kwh", type=float,
                        help="Optional expected static capacity; a target mismatch is refused")
    parser.add_argument("--battery-percent", type=float, default=80)
    parser.add_argument("--consumption", type=float, default=20)
    parser.add_argument("--idle-power-kw", type=float, default=0.8)
    parser.add_argument("--time-scale", type=float, default=1)
    parser.add_argument("--display-inspection", action="store_true",
                        help="Publish synthetic Park gear for isolated UI inspection; not realistic driving")
    parser.add_argument("--headless", action="store_true", help="Publish one reproducible model step and exit")
    parser.add_argument("--speed", type=float, default=0, help="Headless speed in km/h")
    parser.add_argument("--advance-seconds", type=float, default=0, help="Headless virtual step duration")
    parser.add_argument("--auto-profile", action="store_true", help="Start the control window's automatic profile")
    parser.add_argument("--run-for-seconds", type=float, help="Close a recorded control-window run after this duration")
    parser.add_argument("--report", type=Path, help="Save model state and actual VHAL readback as JSON")
    args = parser.parse_args()
    try:
        model = simulator_from_args(args)
        publisher = AdbVehiclePublisher(args.serial, args.adb)
        if args.headless:
            initial_state = model.snapshot()
            model.set_speed(args.speed)
            state = model.advance(args.advance_seconds)
            publisher.connect(root=args.root)
            model = simulator_from_args(args, publisher.capacity_kwh)
            initial_state = model.snapshot()
            model.set_speed(args.speed)
            state = model.advance(args.advance_seconds)
            publisher.initialize(initial_state, args.display_inspection)
            publisher.publish(state, args.display_inspection)
            report = json.dumps(snapshot_report(model, publisher, args.display_inspection), indent=2)
            if args.report:
                args.report.parent.mkdir(parents=True, exist_ok=True)
                args.report.write_text(report + "\n", encoding="utf-8")
            print(report)
        else:
            run_window(args, publisher)
    except Exception as error:
        parser.exit(1, f"Simulator stopped: {error}\n")


if __name__ == "__main__":
    main()