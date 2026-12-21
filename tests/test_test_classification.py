import os
from pathlib import Path
import shutil
import subprocess
import sys

import pytest


ROOT = Path(__file__).resolve().parents[1]


@pytest.mark.integration
@pytest.mark.parametrize("decorators, expected_code, expected_output, selection", [
    ("@pytest.mark.unit", 0, "test_classification_probe.py::test_probe", ()),
    ("", 4, "exactly one primary category", ()),
    ("@pytest.mark.unit\n@pytest.mark.contract", 4, "exactly one primary category", ()),
    ("@pytest.mark.misspelled_category", 2, "not found in `markers`", ()),
    ("", 4, "exactly one primary category", ("-m", "unit")),
    ("@pytest.mark.unit\n@pytest.mark.contract", 4, "exactly one primary category", ("-m", "integration")),
])
def test_pytest_rejects_missing_conflicting_and_unknown_categories(
    tmp_path, decorators, expected_code, expected_output, selection
):
    shutil.copy2(ROOT / "pytest.ini", tmp_path / "pytest.ini")
    tests = tmp_path / "tests"
    tests.mkdir()
    shutil.copy2(ROOT / "tests/conftest.py", tests / "conftest.py")
    (tests / "test_classification_probe.py").write_text(
        f"import pytest\n{decorators}\ndef test_probe():\n    assert True\n", encoding="utf-8"
    )
    environment = os.environ.copy()
    environment.pop("PYTEST_ADDOPTS", None)
    environment["PYTEST_DISABLE_PLUGIN_AUTOLOAD"] = "1"
    result = subprocess.run(
        [sys.executable, "-m", "pytest", "--collect-only", "-q", *selection],
        cwd=tmp_path,
        env=environment,
        capture_output=True,
        text=True,
        timeout=30,
    )
    assert result.returncode == expected_code, result.stdout + result.stderr
    assert expected_output in result.stdout + result.stderr