"""Regression tests for the CI gates, using the same CLI as the workflows."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


class BuildChecks(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def rejected(self, reason, *args):
        tool = Path(__file__).with_name("check-build.py")
        result = subprocess.run([sys.executable, tool, *args], capture_output=True, text=True)
        self.assertNotEqual(0, result.returncode)
        self.assertIn(reason, result.stderr)

    def test_wrong_tag_never_stages_files(self):
        output = self.root / "release"
        self.rejected("does not match", "package", "--tag", "0.0.0.999999", "--destination", output)
        self.assertFalse(output.exists())

    def test_optional_suite_must_actually_run(self):
        path = self.root / "report.json"
        suite = "EtFuturumInstalledTest"
        name = "minefantasy2:" + suite
        report = {
            "configuration": {"tests": name},
            "status": "passed",
            "exitCode": 0,
            "counts": {"passed": 1, "failed": 0, "timedOut": 0, "incomplete": 0, "diagnosticErrors": 0},
            "tests": [{"classname": name, "status": "passed"}, {"classname": name, "status": "skipped"}],
        }
        path.write_text(json.dumps(report), encoding="utf-8")
        self.rejected("missing, skipped or failed", "report", path, "--suite", suite)
        self.rejected("Expected a report", "report", path)


if __name__ == "__main__":
    unittest.main()
