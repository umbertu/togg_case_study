import pytest


PRIMARY_CATEGORIES = frozenset({"unit", "integration", "contract", "e2e"})


def pytest_collection_modifyitems(items):
    invalid = []
    for item in items:
        categories = PRIMARY_CATEGORIES.intersection(mark.name for mark in item.iter_markers())
        if len(categories) != 1:
            invalid.append(f"{item.nodeid}: {', '.join(sorted(categories)) or 'unclassified'}")
    if invalid:
        raise pytest.UsageError(
            "Every test needs exactly one primary category: unit, integration, contract or e2e.\n"
            + "\n".join(invalid)
        )