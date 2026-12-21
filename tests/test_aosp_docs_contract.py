from pathlib import Path
from zipfile import ZipFile
import json
import re
import xml.etree.ElementTree as ET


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
    archive = ROOT / "sdk_image" / "sdk-repo-linux-system-images.zip"
    handoff = (ROOT / "docs" / "AAOS_HANDOFF.md").read_text()

    assert archive.is_file()
    assert archive.stat().st_size > 900_000_000
    assert "prebuilt Android 16 / API 36 automotive emulator package" in handoff
    assert "not an AOSP source checkout" in handoff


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
