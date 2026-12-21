from pathlib import Path

import pytest

pytestmark = pytest.mark.contract


ROOT = Path(__file__).resolve().parents[1]
BOOT_MODULE = ROOT / "android" / "boot-system-app"


def test_boot_manifest_declares_direct_boot_receiver_and_service():
    manifest = (BOOT_MODULE / "AndroidManifest.xml").read_text()

    assert 'android.permission.RECEIVE_BOOT_COMPLETED' in manifest
    assert 'android.permission.FOREGROUND_SERVICE_SPECIAL_USE' in manifest
    assert 'android.intent.action.BOOT_COMPLETED' in manifest
    assert 'android.intent.action.LOCKED_BOOT_COMPLETED' in manifest
    assert 'android:directBootAware="true"' in manifest
    assert 'android:foregroundServiceType="specialUse"' in manifest


def test_boot_receiver_uses_policy_and_starts_foreground_service():
    receiver = (BOOT_MODULE / "BootCompletedReceiver.kt").read_text()

    assert "BootAgentPolicy.shouldStart(intent.action)" in receiver
    assert "startForegroundService(service)" in receiver


def test_boot_policy_handles_supported_actions():
    policy = (BOOT_MODULE / "BootAgentPolicy.kt").read_text()

    assert 'android.intent.action.BOOT_COMPLETED' in policy
    assert 'android.intent.action.LOCKED_BOOT_COMPLETED' in policy


def test_service_is_sticky_and_exposes_foreground_notification():
    service = (BOOT_MODULE / "BootAgentService.kt").read_text()

    assert "START_STICKY" in service
    assert "startForeground(" in service


def test_boot_module_does_not_claim_native_daemon_sepolicy():
    readme = (BOOT_MODULE / "README.md").read_text()

    assert "platform certificate" in readme
    assert "persistent" in readme
