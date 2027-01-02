import json
import os
import subprocess
from pathlib import Path

TASKS = {
    "shared-android": ":shared:testDebugUnitTest",
    "shared-js": ":shared:jsTest",
    "app-android": ":composeApp:testDebugUnitTest",
    "app-js": ":composeApp:jsTest",
    "console": ":webConsole:jsTest",
}
ANDROID = {"shared-android", "app-android"}
WEB = {"shared-js", "app-js", "console", "repository"}
KOTLIN = ANDROID | WEB
ALL = KOTLIN | {"functions", "rules"}


def affected(path):
    module, _, rest = path.partition("/")
    if path.endswith(".md") and (module == "docs" or not rest or rest == "CLAUDE.md"):
        return set()
    if module == "functions":
        return {"functions"}
    if module == "firestore-tests":
        return {"rules"}
    if path in {"firestore.rules", "firestore.indexes.json"}:
        return {"rules", "repository", "functions"}
    if path == "firebase.emulator-tests.json":
        return {"repository"}
    if module in {"gradle", "gradlew", "gradlew.bat", "gradle.properties",
                  "build.gradle.kts", "settings.gradle.kts", "kotlin-js-store"}:
        return KOTLIN
    if module == "webConsole":
        return {"console"}
    if module == "composeApp":
        if rest.startswith(("src/androidMain/", "src/androidUnitTest/", "src/mobileMain/")):
            return {"app-android"}
        if rest.startswith(("src/jsMain/", "src/jsTest/")):
            return {"app-js"}
        if rest.startswith("src/common"):
            return {"app-android", "app-js"}
        # Build configuration and google-services placeholder affect all Gradle jobs.
        return KOTLIN
    if module == "shared":
        if rest.startswith("src/androidMain/"):
            return ANDROID
        if rest.startswith("src/jsMain/"):
            return WEB
        if rest.startswith("src/androidUnitTest/"):
            return {"shared-android"}
        if rest.startswith("src/jsTest/"):
            return {"shared-js", "repository"}
        if rest.startswith("src/commonTest/"):
            return {"shared-android", "shared-js", "repository"}
        if rest.startswith("emulator-tests/"):
            return {"repository"}
        return KOTLIN
    return ALL


def select(paths):
    selected = set()
    for path in paths:
        selected.update(affected(path))
    return selected


def detect():
    if os.environ["GITHUB_EVENT_NAME"] != "pull_request" or os.environ["GITHUB_BASE_REF"] == "master":
        return ALL
    try:
        # Compare the tested merge commit with its base. Treat moves as delete + add.
        diff = subprocess.check_output(
            ["git", "diff", "--no-renames", "--name-only", "-z", "HEAD^1", "HEAD", "--"]
        )
        if diff:
            return select(os.fsdecode(diff).rstrip("\0").split("\0"))
    except (OSError, subprocess.CalledProcessError):
        pass
    print("::warning::No reliable diff, running all tests")
    return ALL


def outputs(selected):
    jobs = [{"name": key, "task": task} for key, task in TASKS.items() if key in selected]
    return {"matrix": {"include": jobs}, "unit": bool(jobs),
            **{key: key in selected for key in ("repository", "functions", "rules")}}


if __name__ == "__main__":
    result = outputs(detect())
    print(result)
    with Path(os.environ["GITHUB_OUTPUT"]).open("a") as output:
        for key, value in result.items():
            print(f"{key}={json.dumps(value)}", file=output)
