from pathlib import Path
import argparse
from textwrap import dedent

from PIL import Image
from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.dml import MSO_LINE_DASH_STYLE
from pptx.enum.shapes import MSO_CONNECTOR, MSO_SHAPE
from pptx.util import Inches, Pt
from reportlab.lib.colors import HexColor
from reportlab.pdfbase.pdfmetrics import stringWidth
from reportlab.pdfgen import canvas


ROOT = Path(__file__).resolve().parents[1]
WIDTH, HEIGHT = 960, 540
INK, MUTED, TEAL = "142B36", "506B78", "007F89"
ORANGE, WHITE, BACKGROUND = "A45A13", "FFFFFF", "F5F8FA"


def source_excerpt(relative_path, start, end):
    lines = (ROOT / relative_path).read_text(encoding="utf-8").splitlines()
    first = next(index for index, line in enumerate(lines) if start in line)
    last = next(index for index in range(first, len(lines)) if end in lines[index])
    return dedent("\n".join(lines[first:last + 1])), first + 1


def wrapped(text, width, size, font):
    lines = []
    for paragraph in text.split("\n"):
        current = ""
        for word in paragraph.split():
            candidate = f"{current} {word}".strip()
            if current and stringWidth(candidate, font, size) > width:
                lines.append(current)
                current = word
            else:
                current = candidate
        lines.append(current)
    return lines


class Deck:
    def __init__(self, output):
        self.output = output
        output.mkdir(parents=True, exist_ok=True)
        self.pdf = canvas.Canvas(str(output / "TruX_Architecture.pdf"), pagesize=(WIDTH, HEIGHT))
        self.pdf.setTitle("TruX AAOS Architecture and Delivery Review")
        self.presentation = Presentation()
        self.presentation.slide_width = Inches(13.333333)
        self.presentation.slide_height = Inches(7.5)
        self.slide = None
        self.notes = []
        self.page = 0
        self.text_bounds = []

    def rectangle(self, x, y, width, height, fill, border=None, dashed=False):
        self.pdf.setFillColor(HexColor("#" + fill))
        self.pdf.setStrokeColor(HexColor("#" + (border or fill)))
        self.pdf.setLineWidth(1.5)
        self.pdf.setDash(5, 3) if dashed else self.pdf.setDash()
        self.pdf.rect(x, HEIGHT - y - height, width, height, fill=1, stroke=bool(border))
        shape = self.slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(x / 72), Inches(y / 72), Inches(width / 72), Inches(height / 72))
        shape.fill.solid()
        shape.fill.fore_color.rgb = RGBColor.from_string(fill)
        shape.line.color.rgb = RGBColor.from_string(border or fill)
        shape.line.width = Pt(1.5)
        if dashed:
            shape.line.dash_style = MSO_LINE_DASH_STYLE.DASH

    def text(self, x, y, width, text, size=18, color=INK, bold=False, code=False):
        font = "Courier" if code else "Helvetica-Bold" if bold else "Helvetica"
        lines = wrapped(text, width, size, font)
        line_height = size * 1.28
        height = len(lines) * line_height + 3
        if x < 0 or y < 0 or x + width > WIDTH or y + height > HEIGHT:
            raise ValueError(f"Text outside slide {self.page}: {text}")
        self.text_bounds.append((self.page, y, y + height))
        self.pdf.setDash()
        self.pdf.setFillColor(HexColor("#" + color))
        self.pdf.setFont(font, size)
        for index, line in enumerate(lines):
            self.pdf.drawString(x, HEIGHT - y - size - index * line_height, line)
        shape = self.slide.shapes.add_textbox(Inches(x / 72), Inches(y / 72), Inches(width / 72), Inches(height / 72))
        frame = shape.text_frame
        frame.margin_left = frame.margin_right = frame.margin_top = frame.margin_bottom = 0
        frame.word_wrap = False
        for index, line in enumerate(lines):
            paragraph = frame.paragraphs[0] if index == 0 else frame.add_paragraph()
            paragraph.text = line
            paragraph.font.name = "Consolas" if code else "Arial"
            paragraph.font.size = Pt(size)
            paragraph.font.bold = bold
            paragraph.font.color.rgb = RGBColor.from_string(color)
            paragraph.space_after = Pt(0)
            paragraph.line_spacing = 1.28
        return height

    def begin(self, title, subtitle, notes):
        self.page += 1
        self.slide = self.presentation.slides.add_slide(self.presentation.slide_layouts[6])
        self.rectangle(0, 0, WIDTH, HEIGHT, BACKGROUND)
        self.rectangle(0, 0, WIDTH, 8, TEAL)
        self.text(36, 25, 888, title, 30, bold=True)
        self.text(36, 72, 888, subtitle, 14, MUTED)
        self.text(36, 513, 850, "TruX case study | Presentation updated 20 Dec 2026 | Platform integration pending", 10, MUTED)
        self.text(914, 513, 35, str(self.page), 10, MUTED)
        self.slide.notes_slide.notes_text_frame.text = notes
        self.notes.append(f"## {self.page}. {title}\n\n{notes}\n")

    def end(self):
        self.pdf.showPage()

    def box(self, x, y, width, height, title, detail, pending=False):
        self.rectangle(x, y, width, height, "FFF0DE" if pending else "E2F0F1", ORANGE if pending else TEAL, pending)
        self.text(x + 14, y + 10, width - 28, title, 17, ORANGE if pending else TEAL, True)
        self.text(x + 14, y + 38, width - 28, detail, 13)

    def arrow(self, start_x, start_y, end_x, end_y, pending=False):
        color = ORANGE if pending else TEAL
        self.pdf.setStrokeColor(HexColor("#" + color))
        self.pdf.setLineWidth(2)
        self.pdf.setDash(4, 3) if pending else self.pdf.setDash()
        self.pdf.line(start_x, HEIGHT - start_y, end_x, HEIGHT - end_y)
        connector = self.slide.shapes.add_connector(MSO_CONNECTOR.STRAIGHT, Inches(start_x / 72), Inches(start_y / 72), Inches(end_x / 72), Inches(end_y / 72))
        connector.line.color.rgb = RGBColor.from_string(color)
        connector.line.width = Pt(2)
        if pending:
            connector.line.dash_style = MSO_LINE_DASH_STYLE.DASH
        self.pdf.setDash()
        self.pdf.setFillColor(HexColor("#" + color))
        tip = self.pdf.beginPath()
        tip.moveTo(end_x, HEIGHT - end_y)
        if end_y > start_y:
            tip.lineTo(end_x - 5, HEIGHT - end_y + 9)
            tip.lineTo(end_x + 5, HEIGHT - end_y + 9)
            shape_type, left, top, width, height = MSO_SHAPE.DOWN_ARROW, end_x - 5, end_y - 10, 10, 10
        else:
            tip.lineTo(end_x + 9, HEIGHT - end_y - 5)
            tip.lineTo(end_x + 9, HEIGHT - end_y + 5)
            shape_type, left, top, width, height = MSO_SHAPE.LEFT_ARROW, end_x, end_y - 5, 10, 10
        tip.close()
        self.pdf.drawPath(tip, fill=1, stroke=0)
        arrow = self.slide.shapes.add_shape(shape_type, Inches(left / 72), Inches(top / 72), Inches(width / 72), Inches(height / 72))
        arrow.fill.solid()
        arrow.fill.fore_color.rgb = RGBColor.from_string(color)
        arrow.line.color.rgb = RGBColor.from_string(color)

    def points(self, x, y, width, items):
        for title, detail in items:
            self.text(x, y, width, title, 19, TEAL, True)
            height = self.text(x, y + 31, width, detail, 16)
            y += height + 56

    def image(self, path, x, y, width, height):
        with Image.open(path) as bitmap:
            scale = min(width / bitmap.width, height / bitmap.height)
            draw_width, draw_height = bitmap.width * scale, bitmap.height * scale
        left, top = x + (width - draw_width) / 2, y + (height - draw_height) / 2
        self.pdf.drawImage(str(path), left, HEIGHT - top - draw_height, width=draw_width, height=draw_height)
        self.slide.shapes.add_picture(str(path), Inches(left / 72), Inches(top / 72), Inches(draw_width / 72), Inches(draw_height / 72))

    def code_example(self, relative_path, start, end, explanation, reason, proof, size=14):
        snippet, first_line = source_excerpt(relative_path, start, end)
        self.rectangle(36, 118, 554, 253, "EAF0F3", TEAL)
        self.text(50, 130, 526, f"{Path(relative_path).name} / line {first_line}", 14, TEAL, True)
        self.text(50, 171, 526, snippet, size, code=True)
        self.points(622, 125, 302, [("What it does", explanation), ("Why this design", reason)])
        self.rectangle(36, 398, 888, 78, "E2F0F1")
        self.text(50, 410, 860, proof, 16)
        self.slide.notes_slide.notes_text_frame.text += f"\n\nWhat: {explanation}\nWhy: {reason}\nEvidence: {proof}\n\nExact source: {relative_path}, starting at line {first_line}.\n\n{snippet}"
        self.notes[-1] += f"\nWhat: {explanation}\n\nWhy: {reason}\n\nEvidence: {proof}\n\nSource: `{relative_path}`, starting at line {first_line}.\n\n```kotlin\n{snippet}\n```\n"

    def finish(self):
        self.pdf.save()
        self.presentation.save(str(self.output / "TruX_Architecture.pptx"))
        (self.output / "Presenter_Notes.md").write_text("# Presenter Notes\n\n" + "\n".join(self.notes), encoding="utf-8")
        print(f"Created {self.page} slides in PDF and editable PowerPoint: {self.output}")


def build(output):
    deck = Deck(output)
    deck.begin("TruX / Android Automotive", "Architecture, technical decisions and assignment readiness", "Introduce this as a runnable case-study application plus platform integration preparation. Do not claim a custom AAOS image is complete. The central distinction is between the stock emulator VHAL that runs today and the custom provider/SystemUI that must be integrated into the incoming AAOS source.")
    deck.text(40, 139, 560, "A working driving display.\nA clear path to a custom platform.", 35, bold=True)
    deck.text(40, 265, 535, "Kotlin HMI + native SystemUI integration + boot agent + C++ property provider + reproducible tests", 23, TEAL)
    deck.rectangle(40, 403, 880, 68, "E2F0F1")
    deck.text(56, 420, 845, "Verified: delivered SDK image boot/API 36, APK deployment, stock VHAL, Celsius and TruX HOME; 44 repository tests and 4 JVM calculations.", 18)
    deck.end()

    deck.begin("Assignment coverage", "All five requirements are tracked; platform acceptance is not yet complete.", "Walk through each row. Task 1 needs a custom image and a real launcher/SystemUI replacement. Task 2 has source and a corrected permission, but no reboot proof. Task 3 has a C++ property provider, not yet an AIDL/HIDL Vehicle service. Task 4 reads the stock emulator service today. Task 5 now has documentation and presentation artifacts; publishing and target-specific reproduction remain pending.")
    rows = [
        ("1 / Custom AAOS + UI", "Launcher source; native overlay generator", "Build image; replace HOME; validate native UI"),
        ("2 / Boot system app", "Direct-boot receiver + foreground service", "Include/sign app; verify locked/unlocked boot"),
        ("3 / Own VHAL", "C++ provider + property contract + simulator", "Bind to Vehicle service; VINTF / SELinux"),
        ("4 / VHAL application", "Running app reads stock emulator VHAL", "Prove reads from our own Task 3 provider"),
        ("5 / Documentation", "Build/run/tests + architecture + handoff", "Reproduce custom image; publish and submit"),
    ]
    deck.text(48, 99, 207, "REQUIREMENT", 11, MUTED, True)
    deck.text(267, 99, 290, "AVAILABLE NOW", 11, TEAL, True)
    deck.text(575, 99, 331, "PENDING IMPLEMENTATION", 11, ORANGE, True)
    for index, (requirement, current, pending) in enumerate(rows):
        top = 119 + index * 70
        deck.rectangle(36, top, 888, 64, WHITE if index % 2 == 0 else "EAF0F3")
        deck.text(48, top + 9, 207, requirement, 16, bold=True)
        deck.text(267, top + 9, 290, current, 14, TEAL)
        deck.text(575, top + 9, 331, pending, 14, ORANGE)
    deck.end()

    deck.begin("System architecture", "Solid boxes: running/reference components. Dashed boxes: pending target integration.", "Explain that the HMI and native SystemUI are different processes and ownership boundaries. The HMI consumes CarService APIs; it does not draw the real climate dock. The boot agent is an independent system application. The native C++ provider is not connected to stock emulator VHAL, so the dashed connection is future work. On arrival of AAOS source, integrate into the target's existing Vehicle service rather than inventing a second incompatible service.")
    deck.box(36, 122, 270, 86, "Vehicle monitor / Kotlin", "Activity -> repository -> Canvas UI")
    deck.box(332, 122, 278, 86, "Native CarSystemUI", "Seat/HVAC resource integration", True)
    deck.box(636, 122, 288, 86, "Boot agent", "Receiver -> foreground service", True)
    deck.arrow(171, 208, 171, 253)
    deck.arrow(471, 208, 471, 253, True)
    deck.text(210, 218, 248, "android.car APIs / callbacks", 15, TEAL)
    deck.box(36, 253, 574, 74, "AAOS CarService", "Property access, permissions and subscriptions")
    deck.arrow(171, 327, 171, 374)
    deck.text(210, 337, 300, "Vehicle service boundary", 15, TEAL)
    deck.box(36, 374, 574, 85, "Vehicle HAL", "Stock emulator backend works today")
    deck.box(636, 374, 288, 85, "Our C++ provider", "Target adapter -> Vehicle HAL", True)
    deck.arrow(636, 415, 610, 415, True)
    deck.end()

    deck.begin("Vehicle data path", "Units and status are normalized once, at the repository boundary.", "Speed arrives as meters per second, then becomes kilometers per hour. Battery level/capacity are Wh, and remaining range is meters. Reflective loading is used because the standalone public SDK does not ship android.car; the platform build can use android.car. Mention that the app has waiting/unavailable states and cleanup, but disconnect/error behavior still needs target validation. Never claim the Python simulator is the emulator VHAL backend.")
    deck.points(36, 120, 424, [
        ("Native / VHAL boundary", "VEHICLE_SPEED: 0x11600207, float m/s\nProvider validates finite values and range."),
        ("AAOS permission boundary", "CarService + CarPropertyManager\nCAR_SPEED / CAR_ENERGY / CAR_INFO."),
        ("Application boundary", "SpeedState snapshot -> Canvas render\nCallbacks do not expose raw HAL units to UI."),
    ])
    deck.box(500, 123, 424, 102, "Speed", "m/s x 3.6 -> km/h")
    deck.box(500, 246, 424, 102, "Energy", "Battery Wh / capacity Wh x 100 -> percent")
    deck.box(500, 369, 424, 102, "Range", "VHAL meters / 1000 -> kilometers")
    deck.end()

    deck.begin("Code example / reading speed", "Read -> validate -> convert -> display. The UI never needs to know VHAL units.", "Say: We validate the speed once in the repository, convert it from meters per second to kilometers per hour, and send a clean state to the UI. If the value is invalid, it becomes unavailable instead of displaying a misleading speed. Example: 10 m/s becomes 36 km/h. This is source-level logic with structural tests and local stock-VHAL runtime verification; it is not proof of our own native backend.")
    deck.code_example(
        "android/vehicle-signal-monitor/VehicleSignalRepository.kt",
        "val speedMps = (rawSpeed as? Number)", "speedUnavailable = speedMps == null",
        "Reject invalid speed; convert m/s to km/h; flag unavailable values.",
        "One repository boundary keeps units and validation out of drawing code.",
        "Example: 10 m/s -> 36 km/h. Evidence: app contract tests and stock-emulator VHAL reads; custom backend still pending.",
    )
    deck.end()

    deck.begin("Live data vs simulation", "Keep the evidence boundary visible during the demonstration.", "Live mode reads the emulator's real CarService property path. Auto Drive simulates speed, gear, battery and power within the app; it does not write read-only vehicle speed back to VHAL. Turn/mode cycles are UI simulation. Map is a static supplied image. Camera pages use reference photographs and schematic surround elements, not physical cameras, generated photorealistic images or Android EVS.")
    deck.box(36, 120, 424, 95, "LIVE / DELIVERED SDK", "API 36 / Android 16; stock VHAL speed / gear / battery / range")
    deck.box(500, 120, 424, 95, "AUTO DRIVE", "App-local simulated driving state")
    deck.points(36, 247, 888, [
        ("Power and arrival charge are estimates", "No measured traction-power signal is available on this emulator."),
        ("Map and cameras are presentation aids", "Static map image; low-resolution camera references; no live routing or camera feed."),
    ])
    deck.end()

    deck.begin("Code example / starting at boot", "A small receiver starts the service; the service owns ongoing work.", "Say: Android sends a boot broadcast. Our policy accepts only supported boot actions, then the receiver starts a foreground service on Android 8 and later. The receiver does not perform long-running work. The service shows a notification and returns START_STICKY. Direct boot and special-use declarations are in the manifest, but platform signing, grants and real reboot verification still need the target image. START_STICKY is a restart request, not a guarantee of persistence.")
    deck.code_example(
        "android/boot-system-app/BootCompletedReceiver.kt",
        "if (BootAgentPolicy.shouldStart(intent.action))", "context.startForegroundService(service)",
        "Accept the boot action and start the foreground boot service.",
        "Keep the receiver short; let the service own lifecycle and notification.",
        "Evidence: boot contract tests verify actions, service startup and permissions. Actual locked/unlocked boot remains a target acceptance test.",
        size=13,
    )
    deck.end()

    deck.begin("Native SystemUI and boot", "System-wide behavior belongs to the platform, not the driving activity.", "The seat overlay preserves native navigation, dock, assistant and keyguard containers. Seat areas 1/16 and 4/64 were verified on the local emulator only; incoming target IDs may differ. The generator only supports a linear Android 16 bottom bar, so it must be adapted if the supplied AAOS target is different. The boot agent receives locked and unlocked boot and starts a sticky foreground service. The special-use foreground permission has been corrected, but signing, policy and actual boot behavior are pending.")
    deck.points(36, 120, 424, [
        ("Native seat controls", "Generate resources for CarSystemUI, not another app-owned climate row."),
        ("VHAL-backed widgets", "Existing SeatTemperatureLevelButton\nDriver: 1 / 16; passenger: 4 / 64."),
        ("Platform safety", "Preserve notifications, keyguard and navigation. Never replace SystemUI with a scaffold activity."),
    ])
    deck.points(500, 120, 424, [
        ("Boot receiver", "LOCKED_BOOT_COMPLETED and BOOT_COMPLETED."),
        ("Foreground service", "Direct-boot aware; visible notification; START_STICKY; specialUse permission declared."),
        ("Still to prove", "Image inclusion, signing, foreground policy, reboot and user-unlock lifecycle."),
    ])
    deck.end()

    deck.begin("Driving display demonstration", "Simple workflow: Live -> Auto -> route/charge -> cameras -> Back.", "Show Live speed before enabling Auto so the reviewer can distinguish the actual VHAL path. Demonstrate turn/mode cycling, fixed route, gear controls, remaining range and estimated arrival charge. Open Cameras and return without resetting the trip. Explain that the map marker follows the photographed segment but is not GPS tracking. Camera replacement is an open visual enhancement, not an assignment blocker.")
    screenshot = output / "dashboard.png"
    if screenshot.exists():
        deck.image(screenshot, 36, 114, 610, 365)
        deck.points(680, 129, 244, [
            ("Readable instruments", "Sharp panels, clear modes and separated controls."),
            ("Honest simulation", "Estimated power/charge; static map; photographic camera demo."),
        ])
    else:
        deck.text(36, 136, 888, "Launch the vehicle monitor on the AAOS emulator.\nShow Live VHAL reads, then Auto Drive, estimated charge and camera navigation.", 25)
    deck.end()

    deck.begin("Energy estimation", "Arrival charge and intercity ETA use different, explicit assumptions.", "Give a numerical example: 80% of a 100 kWh pack is 80 kWh available. For 200 km at 50 km/h and 10 kW average power, travel takes 4 hours and uses 40 kWh, leaving 40%. Actual app simulation assumes an 88.5 kWh pack. Missing/low-speed samples wait instead of showing a misleading number. ETA separately uses 90/98/105 km/h cruise assumptions and is not a traffic prediction.")
    deck.text(36, 128, 888, "Energy needed = AVG power x remaining distance / AVG speed", 23, TEAL, True)
    deck.text(36, 185, 888, "Arrival % = max(0, current energy - energy needed) / capacity x 100", 22, bold=True)
    deck.box(36, 263, 424, 106, "Worked example", "80% / 100 kWh; 200 km; 50 km/h; 10 kW\n4 h x 10 kW = 40 kWh -> arrival 40%")
    deck.box(500, 263, 424, 106, "Safety of the estimate", "Unknown samples -> waiting\nInsufficient energy -> charging required")
    deck.text(36, 402, 888, "Delivered image evidence: 0 m/s, 150,000 Wh, 50,000 m range, Park, and Celsius. ETA uses 90 / 98 / 105 km/h. Capacity: 88.5 kWh.", 19, MUTED)
    deck.end()

    deck.begin("Code example / arrival battery", "Pure Kotlin math makes the estimate easy to explain and test.", "Say: First estimate energy needed from average power and remaining travel time. Then subtract that energy from the currently available battery energy. Clamp the displayed result to 0-100 percent, and separately report whether charging is required. The function has no Android dependencies, so JVM tests can execute the calculation directly. Explain the 80-percent / 100-kWh / 200-km example: at 50 km/h and 10 kW, arrival charge is 40 percent. The calculation is a simulation estimate, not measured traction-energy prediction.")
    deck.code_example(
        "android/vehicle-signal-monitor/TripEnergyEstimator.kt",
        "val requiredEnergyKWh =", "requiredEnergyKWh > availableEnergyKWh,",
        "Subtract expected trip energy from current battery energy.",
        "No Android dependencies: fast JVM tests and a clear charging warning.",
        "Proof: TripEnergyEstimatorTest estimates 40% arrival; checks insufficient energy, invalid input and arrival at destination (4 JVM tests).",
        size=12,
    )
    deck.end()

    deck.begin("Build, run and test", "The standalone workflow is reproducible now; platform commands need the target checkout.", "Run these commands from the repository root. Android Studio JDK and Android SDK must be configured. The Python tests include many structural contracts; they are not equivalent to native platform integration tests. JVM tests execute the pure arrival calculation. After incoming AAOS integration, add image-build and reboot/VHAL smoke tests. Avoid calling a placeholder target command a verified platform build.")
    deck.text(36, 119, 888, "python -m pip install -r requirements.txt\npython -m pytest -q", 20, code=True)
    deck.text(36, 204, 888, ".\\android\\vehicle-signal-monitor\\gradlew.bat `\n  -p android\\vehicle-signal-monitor `\n  assembleDebug testDebugUnitTest", 18, code=True)
    deck.text(36, 317, 888, "Use installDebug to deploy; launch:\nadb shell am start -n com.togg.trux.vehicle/.MainActivity", 18, code=True)
    deck.text(36, 385, 888, "Prerequisites: Android SDK 36 + JDK 17+. Set JAVA_HOME and ANDROID_HOME as documented in README.", 13, MUTED)
    deck.rectangle(36, 414, 888, 61, "E2F0F1")
    deck.text(50, 426, 860, "Evidence: API 36 image booted; monitor/launcher/boot APKs installed; stock VHAL proved; HOME set runtime. Native source image / boot-agent privilege / own provider remain pending.", 18)
    deck.end()

    deck.begin("AAOS integration handoff", "First inspect the target; then integrate only compatible components.", "Request the source checkout or exact repo manifest/branch, product/lunch target, host Linux environment, signing policy and bootable image configuration. A zip of built images is not the same as modifiable source. Identify AIDL vs HIDL, SystemUI layout/version and VHAL area IDs before adapting. The output of integration must be a reproducibly bootable custom image, not merely an APK installed onto a stock emulator.")
    deck.points(36, 120, 424, [
        ("1. Identify the platform", "Branch/repo manifest, lunch target, Linux host, image format and signing policy."),
        ("2. Inspect native contracts", "Vehicle AIDL/HIDL version, property configs, seat areas and SystemUI hierarchy."),
        ("3. Integrate source", "Launcher + boot agent + monitor + trusted native UI resources + provider adapter."),
    ])
    deck.points(500, 120, 424, [
        ("4. Build a custom image", "Product packages, privileged permissions, VINTF, SELinux and target build."),
        ("5. Verify acceptance", "HOME resolves correctly; native UI survives; boot agent runs; own VHAL reads work."),
        ("6. Capture evidence", "Build logs, reboot logs, property events, screenshots and clean rebuild instructions."),
    ])
    deck.end()

    deck.begin("Risks and next decisions", "Complete platform requirements before expanding presentation-only features.", "Prioritize platform integration over camera polish. Recheck boot foreground policy on the actual API level. Replace reflection with direct car APIs only if the target build supports it without breaking the standalone build. Keep the UI simulator separate from the real native data path. Obtain rights for supplied visual assets before making the repository public. New camera images are blocked on a generation service or high-resolution source frames.")
    deck.points(36, 124, 888, [
        ("Highest priority: own platform path", "Custom image + true SystemUI + boot lifecycle + own VHAL backend."),
        ("Known limitations, not hidden defects", "Simulation is not vehicle actuation; camera crops are not generated high-quality frames."),
        ("Submission readiness", "Rebuild from clean checkout, run acceptance checks, publish repository, send project link."),
    ])
    deck.end()
    deck.finish()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Build matching TruX architecture PDF and editable PowerPoint slides")
    parser.add_argument("--output", type=Path, default=ROOT / "docs" / "presentation")
    build(parser.parse_args().output)