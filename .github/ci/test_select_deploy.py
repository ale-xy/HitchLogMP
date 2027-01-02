import unittest
from unittest.mock import patch

from select_deploy import ALL, WEB, components, develop, history, plan


class DeployTest(unittest.TestCase):
    def test_paths(self):
        cases = {
            "docs/ROADMAP.md": set(),
            ".github/workflows/deploy.yml": set(),
            "functions/test/a.ts": set(),
            "functions/src/index.ts": {"functions"},
            "functions/package-lock.json": {"functions"},
            "firestore.rules": {"rules"},
            "firestore.indexes.json": {"indexes"},
            "firestore-tests/a.js": set(),
            "firebase.json": ALL,
            ".firebaserc": ALL,
            "scripts/web/firebase-env.js": WEB,
            "scripts/firebase-setup/check-dev-callables.sh": {"functions"},
            "gradle/libs.versions.toml": WEB,
            "composeApp/src/androidMain/a": set(),
            "composeApp/src/mobileMain/a": set(),
            "composeApp/src/commonMain/a": {"app"},
            "composeApp/src/jsMain/a": {"app"},
            "shared/src/iosMain/a": set(),
            "shared/src/commonTest/a": set(),
            "shared/src/jsMain/a": WEB,
            "shared/src/commonMain/a": WEB,
            "shared/emulator-tests/run.sh": set(),
            "webConsole/src/jsTest/a": set(),
            "webConsole/src/jsMain/a": {"console"},
            "unknown": ALL,
        }
        for path, expected in cases.items():
            with self.subTest(path=path):
                self.assertEqual(components(path), expected)

    def test_targets(self):
        self.assertEqual(plan(set()), dict(sites=[], firestore=[], tasks="", functions=False))
        self.assertEqual(plan({"functions"})["tasks"], "")
        self.assertEqual(plan({"indexes"})["firestore"], ["indexes"])
        self.assertEqual(plan({"console"})["tasks"], ":shared:jsTest :webConsole:jsTest")
        self.assertEqual(plan({"app"})["tasks"], ":shared:jsTest :composeApp:jsTest")
        self.assertEqual(plan(ALL)["sites"], ["app", "console"])
        prod = plan(ALL, prod=True)
        self.assertEqual(prod["sites"], ["prod"])
        self.assertEqual(len(prod["tasks"].split()), 5)
        self.assertFalse(prod["functions"])
        self.assertFalse(prod["firestore"])

    @patch.dict("os.environ", GITHUB_RUN_ID="4")
    @patch("select_deploy.api")
    @patch("select_deploy.diff")
    def test_recovery(self, diff, api):
        api.side_effect = [
            {"workflow_runs": [
                {"id": 3, "conclusion": "cancelled"},
                {"id": 2, "conclusion": "failure", "head_sha": "partial"},
                {"id": 1, "conclusion": "success", "head_sha": "base"},
            ]},
            {"jobs": []},
            {"jobs": [
                {"name": "Deploy app", "conclusion": "success"},
                {"name": "Cloud Functions (dev)", "conclusion": "failure"},
                {"name": "Deploy console", "conclusion": "skipped"},
            ]},
        ]
        # Functions reverted after failure, app already published, console still pending.
        diff.side_effect = lambda base, head: WEB if base == "base" else set()
        self.assertEqual(develop("head"), {"console", "functions"})
        self.assertEqual(history([], None), {})
