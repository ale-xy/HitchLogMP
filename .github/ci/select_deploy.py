"""Print a deployment plan without publishing. Only --actions writes job outputs."""
import argparse
import json
import os
import subprocess
from pathlib import Path

from select_tests import affected

WEB = {"app", "console"}
ALL = WEB | {"rules", "indexes", "functions"}
# Include names from the previous workflow for the first selective deployment.
JOBS = {
    "Web app and console": WEB,
    "Firestore rules and indexes (dev)": {"rules", "indexes"},
    "Cloud Functions (dev)": {"functions"},
    **{f"Deploy {name}": {name} for name in ALL},
}


def components(path):
    module, _, rest = path.partition("/")
    if path.startswith(("docs/", "plans/", "iosApp/", "firestore-tests/", ".github/")):
        return set()
    if path in {"firebase.json", ".firebaserc"}:
        return ALL
    if path == "firestore.indexes.json":
        return {"indexes"}
    if path == "firestore.rules":
        return {"rules"}
    if path == "firebase.emulator-tests.json":
        return set()
    if path.endswith(".md") and ("/" not in path or rest in {"AGENTS.md", "CLAUDE.md", "README.md"}):
        return set()
    if module == "functions":
        if rest.startswith(("test/", "vitest.", "eslint.")):
            return set()
        return affected(path)
    if path in {"scripts/firebase-setup/check-dev-callables.sh",
                "scripts/firebase-setup/dev-callable-iam.sh"}:
        return {"functions"}
    if path.startswith("scripts/web/"):
        return WEB
    if module in {"composeApp", "shared", "webConsole"}:
        source = rest.split("/")
        if len(source) >= 2 and source[0] == "src" and (
            source[1].endswith("Test") or source[1] in {"androidMain", "iosMain", "mobileMain"}
        ):
            return set()
        if rest in {"proguard-rules.pro", "google-services.json.example"}:
            return set()
        if not affected(path) or rest.startswith("emulator-tests/"):
            return set()
        return {"composeApp": {"app"}, "webConsole": {"console"}, "shared": WEB}[module]
    checks = affected(path)
    if not checks:
        return set()
    return ALL if "functions" in checks else WEB


def diff(base, head):
    data = subprocess.check_output(
        ["git", "diff", "--no-renames", "--name-only", "-z", base, head, "--"]
    )
    selected = set()
    for path in os.fsdecode(data).split("\0"):
        if path:
            selected.update(components(path))
    return selected


def api(endpoint):
    repo = os.environ["GITHUB_REPOSITORY"]
    return json.loads(subprocess.check_output(["gh", "api", f"repos/{repo}/actions/{endpoint}"]))


def history(runs, get_jobs):
    # A successful plan brought every component up to date, including unchanged ones.
    # In later partial runs, only trust jobs that actually finished publishing.
    bases = {}
    retry = set()
    for run in runs:
        if run["conclusion"] == "success":
            for key in ALL - bases.keys() - retry:
                bases[key] = run["head_sha"]
            break
        for job in get_jobs(run["id"]):
            if job["conclusion"] == "skipped":
                continue
            for key in JOBS.get(job["name"], set()) - bases.keys() - retry:
                if job["conclusion"] == "success":
                    bases[key] = run["head_sha"]
                else:
                    # A failed publish may have changed remote state even after a revert.
                    retry.add(key)
    return bases


def develop(head):
    runs = api("workflows/deploy.yml/runs?branch=develop&status=completed&per_page=20")
    previous = [run for run in runs["workflow_runs"] if str(run["id"]) != os.environ["GITHUB_RUN_ID"]]
    bases = history(previous, lambda run: api(f"runs/{run}/jobs")["jobs"])
    selected = ALL - bases.keys()
    for base in set(bases.values()):
        selected.update(key for key in diff(base, head) if bases.get(key) == base)
    return selected


def plan(selected, prod=False):
    sites = ["prod"] if prod else sorted(selected & WEB)
    firestore = [] if prod else sorted(selected & {"rules", "indexes"})
    tasks = []
    if prod:
        tasks += [":shared:testDebugUnitTest", ":composeApp:testDebugUnitTest"]
    if sites:
        tasks.append(":shared:jsTest")
    if prod or "app" in sites:
        tasks.append(":composeApp:jsTest")
    if prod or "console" in sites:
        tasks.append(":webConsole:jsTest")
    return {"sites": sites, "firestore": firestore, "functions": not prod and "functions" in selected,
            "tasks": " ".join(tasks)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--actions", action="store_true")
    parser.add_argument("--base", default="origin/develop")
    args = parser.parse_args()
    if not args.actions:
        print(json.dumps(plan(diff(args.base, "HEAD")), indent=2))
        return
    ref = os.environ["GITHUB_REF"]
    if ref not in {"refs/heads/develop", "refs/heads/master"}:
        raise SystemExit("Unsupported deployment ref")
    prod = ref == "refs/heads/master"
    selected = ALL
    if not prod and os.environ["GITHUB_EVENT_NAME"] == "push":
        selected = develop(os.environ["GITHUB_SHA"])
    result = plan(selected, prod)
    print(result)
    with Path(os.environ["GITHUB_OUTPUT"]).open("a") as output:
        for key, value in result.items():
            print(f"{key}={value if isinstance(value, str) else json.dumps(value)}", file=output)


if __name__ == "__main__":
    main()
