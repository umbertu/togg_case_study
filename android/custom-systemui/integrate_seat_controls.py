import argparse
from pathlib import Path
import xml.etree.ElementTree as ET


ANDROID = "http://schemas.android.com/apk/res/android"
SYSTEMUI = "http://schemas.android.com/apk/res-auto"
ET.register_namespace("android", ANDROID)
ET.register_namespace("systemui", SYSTEMUI)


def seat_controls(front_area: int, rear_area: int) -> ET.Element:
    group = ET.Element("com.android.systemui.car.hvac.TruXSeatControlsView", {
        f"{{{ANDROID}}}layout_width": "wrap_content",
        f"{{{ANDROID}}}layout_height": "match_parent",
        f"{{{ANDROID}}}orientation": "horizontal",
        f"{{{ANDROID}}}gravity": "center",
    })
    for label, area in (("Front", front_area), ("Rear", rear_area)):
        column = ET.SubElement(group, "LinearLayout", {
            f"{{{ANDROID}}}layout_width": "52dp",
            f"{{{ANDROID}}}layout_height": "wrap_content",
            f"{{{ANDROID}}}orientation": "vertical",
            f"{{{ANDROID}}}gravity": "center",
        })
        ET.SubElement(column, "com.android.systemui.car.hvac.SeatTemperatureLevelButton", {
            f"{{{ANDROID}}}layout_width": "48dp",
            f"{{{ANDROID}}}layout_height": "48dp",
            f"{{{ANDROID}}}background": "?android:attr/selectableItemBackgroundBorderless",
            f"{{{ANDROID}}}contentDescription": f"{label} seat heating",
            f"{{{SYSTEMUI}}}hvacAreaId": str(area),
            f"{{{SYSTEMUI}}}seatTemperatureType": "heating",
            f"{{{SYSTEMUI}}}seatTemperatureIconDrawableList": "@array/hvac_heated_seat_default_icons",
        })
        ET.SubElement(column, "TextView", {
            f"{{{ANDROID}}}layout_width": "wrap_content",
            f"{{{ANDROID}}}layout_height": "wrap_content",
            f"{{{ANDROID}}}text": label,
            f"{{{ANDROID}}}textSize": "10sp",
            f"{{{ANDROID}}}textColor": "#FFFFFF",
        })
    return group


def build_overlay(source: Path, output: Path) -> None:
    tree = ET.parse(source)
    root = tree.getroot()
    if root.tag != "com.android.systemui.car.systembar.CarSystemBarView":
        raise ValueError("Expected the native CarSystemBarView layout")
    parents = {child: parent for parent in root.iter() for child in parent}
    controls = {}
    for element in root.iter():
        identifier = element.get(f"{{{ANDROID}}}id", "").split("/")[-1]
        if identifier in ("driver_hvac", "passenger_hvac"):
            controls[identifier] = element
    if set(controls) != {"driver_hvac", "passenger_hvac"}:
        raise ValueError("Native driver/passenger temperature controls are required")
    for identifier, front_area, rear_area in (("driver_hvac", 1, 16), ("passenger_hvac", 4, 64)):
        control = controls[identifier]
        parent = parents[control]
        if parent.tag != "LinearLayout":
            raise ValueError("This integration targets the Android 16 linear bottom bar; adapt other target layouts explicitly")
        if any(element.tag.endswith("SeatTemperatureLevelButton") for element in parent.iter()):
            raise ValueError("Seat controls already exist; use an unmodified target source layout")
    root.set(f"{{{ANDROID}}}background", "#171C1F")
    for identifier, front_area, rear_area in (("driver_hvac", 1, 16), ("passenger_hvac", 4, 64)):
        control = controls[identifier]
        parent = parents[control]
        index = list(parent).index(control)
        parent.insert(index + (1 if identifier == "driver_hvac" else 0), seat_controls(front_area, rear_area))
    ET.indent(tree, space="    ")
    output.parent.mkdir(parents=True, exist_ok=True)
    tree.write(output, encoding="utf-8", xml_declaration=True)


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate a build-time native CarSystemUI seat-heater overlay")
    parser.add_argument("--source", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    arguments = parser.parse_args()
    if arguments.source.resolve() == arguments.output.resolve():
        parser.error("Output must not overwrite the source layout")
    build_overlay(arguments.source, arguments.output)


if __name__ == "__main__":
    main()