import subprocess
import unittest
from unittest.mock import patch

from select_tests import ALL, KOTLIN, detect, outputs, select


class SelectionTest(unittest.TestCase):
    def test_paths(self):
        cases = {
            "docs/ROADMAP.md": set(),
            "README.md": set(),
            "composeApp/src/commonMain/a": {"app-android", "app-js"},
            "composeApp/src/mobileMain/a": {"app-android"},
            "composeApp/src/jsTest/a": {"app-js"},
            "webConsole/src/jsMain/a": {"console"},
            "shared/src/commonMain/a": KOTLIN,
            "shared/src/androidMain/a": {"shared-android", "app-android"},
            "shared/src/jsMain/a": {"shared-js", "app-js", "console", "repository"},
            "shared/src/jsTest/a": {"shared-js", "repository"},
            "shared/src/androidUnitTest/a": {"shared-android"},
            "shared/emulator-tests/run.sh": {"repository"},
            "gradle/libs.versions.toml": KOTLIN,
            "functions/src/a.ts": {"functions"},
            "firestore-tests/a.js": {"rules"},
            "firestore.rules": {"rules", "repository", "functions"},
            "firebase.json": ALL,
            ".github/workflows/pr-tests.yml": ALL,
            "unknown": ALL,
        }
        for path, expected in cases.items():
            with self.subTest(path=path):
                self.assertEqual(select([path]), expected)

    @patch.dict("os.environ", GITHUB_EVENT_NAME="pull_request", GITHUB_BASE_REF="develop")
    @patch("subprocess.check_output")
    def test_diff(self, git):
        git.return_value = b"functions/deleted.ts\0webConsole/new file.kt\0docs/a.md\0"
        self.assertEqual(detect(), {"functions", "console"})
        git.side_effect = subprocess.CalledProcessError(1, "git")
        with patch("builtins.print") as warning:
            self.assertEqual(detect(), ALL)
            warning.assert_called_once()

    def test_full(self):
        for event, base in [("workflow_dispatch", ""), ("pull_request", "master")]:
            with patch.dict("os.environ", GITHUB_EVENT_NAME=event, GITHUB_BASE_REF=base):
                self.assertEqual(detect(), ALL)
        self.assertEqual(len(outputs(ALL)["matrix"]["include"]), 5)
        self.assertFalse(outputs({"functions"})["unit"])
