from pathlib import Path
from zipfile import ZipFile
import json
import re
import xml.etree.ElementTree as ET
from urllib.parse import unquote, urlsplit

import pytest

pytestmark = pytest.mark.contract


ROOT = Path(__file__).resolve().parents[1]
README = (ROOT / "README.md").read_text()
PLAN = (ROOT / "IMPLEMENTATION_PLAN.md").read_text()
GUIDE = (ROOT / "docs" / "AOSP_INTEGRATION.md").read_text()


def test_readme_contains_local_build_and_test_commands():
    assert "python -m pip install -r requirements.txt" in README
    assert "python demo_vhal.py --speed 42.5" in README
    assert "python -m pytest -q" in README


def test_integration_guide_covers_all_platform_modules():
    for name in (
        "TruXLauncher",
        "TruXBootAgent",
        "TruXVehicleMonitor",
        "TruXSystemUI",
        "0x11600207",
    ):
        assert name in GUIDE


def test_plan_records_all_milestones():
    assert "M1" in PLAN
    assert "M6" in PLAN


def test_presentation_and_handoff_artifacts_exist():
    presentation = ROOT / "docs" / "presentation"
    pdf = presentation / "TruX_Architecture.pdf"
    assert pdf.read_bytes().startswith(b"%PDF")
    with ZipFile(presentation / "TruX_Architecture.pptx") as archive:
        slides = [name for name in archive.namelist() if name.startswith("ppt/slides/slide") and name.endswith(".xml")]
        notes = [name for name in archive.namelist() if name.startswith("ppt/notesSlides/notesSlide") and name.endswith(".xml")]
        assert len(slides) == 14
        assert len(notes) == 14
    presenter_notes = (presentation / "Presenter_Notes.md").read_text()
    assert "## 14." in presenter_notes
    assert "Code example / reading speed" in presenter_notes
    assert "Code example / starting at boot" in presenter_notes
    assert "Code example / arrival battery" in presenter_notes
    assert "VehicleSignalRepository.kt" in presenter_notes
    assert "BootCompletedReceiver.kt" in presenter_notes
    assert "TripEnergyEstimatorTest" in presenter_notes
    handoff = (ROOT / "docs" / "AAOS_HANDOFF.md").read_text()
    assert "Pending Acceptance Checklist" in handoff
    assert "Built images alone" in handoff
    assert "special-use foreground-service permission is now declared" in handoff
    assert "Delivered SDK Image Evidence" in handoff
    assert "BP2A.250605.031.A2" in handoff


def test_delivered_sdk_image_is_documented_as_prebuilt_package():
    handoff = (ROOT / "docs" / "AAOS_HANDOFF.md").read_text()

    assert "sdk-repo-linux-system-images.zip" in handoff
    assert "prebuilt Android 16 / API 36 automotive emulator package" in handoff
    assert "not an AOSP source checkout" in handoff
    assert "sdk_image/" in (ROOT / ".gitignore").read_text()


def test_source_manifest_pins_the_upstream_projects():
    manifest = ET.parse(ROOT / "docs/aosp16-pinned-manifest.xml").getroot()
    projects = manifest.findall("project")

    assert len(projects) > 900
    assert all(re.fullmatch(r"[0-9a-f]{40}", project.get("revision", "")) for project in projects)


def test_integrated_acceptance_records_real_reboot_and_provider_rejection():
    evidence = ROOT / "docs/evidence/aaos"
    reboot = json.loads((evidence / "reboot-acceptance.json").read_text(encoding="utf-8-sig"))

    assert reboot["BootCompleted"] == "1"
    assert reboot["BeforeBootId"] != reboot["AfterBootId"]
    assert "com.togg.trux.launcher/.TruXLauncherActivity" in reboot["Home"]
    assert reboot["BootAgentForeground"] is True
    assert "invalid TruX vehicle speed: INVALID_ARG" in (
        evidence / "invalid-speed.txt"
    ).read_text(encoding="utf-8-sig")
    for image in ("home.png", "live-50.png"):
        assert (evidence / image).read_bytes().startswith(b"\x89PNG\r\n\x1a\n")


def test_coupled_simulator_evidence_matches_the_live_vhal_fixture():
    evidence = ROOT / "docs/evidence/vhal-simulator"

    def report(name):
        return json.loads((evidence / name).read_text(encoding="utf-8-sig"))

    initial = report("initial-state.json")
    final = report("virtual-hour.json")
    automatic = report("automatic-profile.json")
    manual = report("manual-controls.json")
    assert initial["displayInspection"] is False
    assert initial["model"]["battery_percent"] == 80
    assert initial["model"]["range_km"] == 600
    assert final["displayInspection"] is True
    assert final["model"]["capacity_kwh"] == initial["model"]["capacity_kwh"]
    assert final["model"]["energy_kwh"] == 107.2
    assert final["model"]["range_km"] == 536
    assert "floatValues: [107200.000000]" in final["vhalReadback"]
    assert "floatValues: [536000.000000]" in final["vhalReadback"]
    assert {0, 30, 60} <= {round(state["speed_kmh"]) for state in manual["history"]}
    assert len(automatic["history"]) >= 8
    assert automatic["model"]["energy_kwh"] < initial["model"]["energy_kwh"]
    for state in automatic["history"]:
        expected = state["energy_kwh"] / state["consumption_kwh_per_100km"] * 100
        assert abs(state["range_km"] - expected) < 1e-8


def test_author_screenshots_are_present_and_linked_in_gallery():
    gallery = (ROOT / "docs/UI_GALLERY.md").read_text(encoding="utf-8")
    names = (
        "dashboard-live.png", "vhal-simulator.png", "camera-360.png",
        "camera-front.png", "camera-right.png", "camera-rear.png", "camera-left.png",
        "mode-eco.png", "mode-normal.png", "mode-sport.png",
        "seat-heating-on.png", "seat-heating-off.png",
    )
    for name in names:
        assert f"screenshots/{name}" in gallery
        assert (ROOT / "docs/screenshots" / name).read_bytes().startswith(b"\x89PNG\r\n\x1a\n")
    assert "docs/screenshots/dashboard-live.png" in README
    assert "What we implemented and verified" in README


def test_overview_and_gallery_relative_links_and_anchors_resolve():
    for document in (ROOT / "README.md", ROOT / "docs/UI_GALLERY.md"):
        text = document.read_text(encoding="utf-8")
        targets = re.findall(r"!?\[[^\]]*\]\(([^)]+)\)", text)
        targets += re.findall(r'<img\b[^>]*\bsrc="([^"]+)"', text)
        for target in targets:
            parsed = urlsplit(target)
            if parsed.scheme or parsed.netloc:
                continue
            path = (document.parent / unquote(parsed.path)).resolve() if parsed.path else document
            assert path.is_relative_to(ROOT), target
            assert path.exists(), f"{document.name}: missing {target}"
            if parsed.fragment and path.suffix == ".md":
                headings = re.findall(r"^#{1,6}\s+(.+)$", path.read_text(encoding="utf-8"), re.MULTILINE)
                slugs = {re.sub(r"[^\w\- ]", "", heading.lower()).replace(" ", "-") for heading in headings}
                assert unquote(parsed.fragment) in slugs, f"{document.name}: missing anchor {target}"
