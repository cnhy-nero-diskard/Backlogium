#!/usr/bin/env python3
"""Record the Roborazzi baselines in CI and copy them into the working tree for review.

A baseline recorded on another JDK or host can fail the verification in CI, so this records the last commit
there. The commit goes to a temporary branch on origin, which means it can stay local until its baselines
are ready to be pushed with it.

    python3 scripts/record_screenshots.py
"""

from __future__ import annotations

import json
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASELINES = "app/src/test/snapshots"
WORKFLOW = "record-screenshots.yml"
ARTIFACT = "roborazzi-baselines"
POLL_SECONDS = 15
ATTEMPTS = 8


class RecordError(Exception):
    """A failure to report without a traceback."""


def run(*command: str) -> str:
    result = subprocess.run(command, cwd=ROOT, capture_output=True, text=True)
    if result.returncode:
        raise RecordError(f"{' '.join(command)}: {result.stderr.strip()}")
    return result.stdout.strip()


def run_patiently(*command: str) -> str:
    """Run a command again after a failure, so that a short network drop does not abandon a recording."""
    for _ in range(ATTEMPTS - 1):
        try:
            return run(*command)
        except RecordError:
            time.sleep(POLL_SECONDS)
    return run(*command)


def record(commit: str) -> str:
    """Record a commit's baselines in CI and return the ID of the workflow run that holds them."""
    branch = f"record-screenshots/{commit[:12]}"
    run("git", "push", "origin", f"{commit}:refs/heads/{branch}")
    try:
        url = run("gh", "workflow", "run", WORKFLOW, "--ref", branch)
        run_id = url.rsplit("/", 1)[-1]
        if not run_id.isdigit():
            raise RecordError("Update the GitHub CLI. This version does not report the run it starts.")
        print(f"Recording {commit[:12]} in {url}", flush=True)
        while True:
            state = json.loads(run_patiently("gh", "run", "view", run_id, "--json", "status,conclusion"))
            if state["status"] == "completed":
                break
            time.sleep(POLL_SECONDS)
    finally:
        # Not run(): a failed cleanup must not replace the error that led here.
        delete = ["git", "push", "origin", "--delete", branch]
        if subprocess.run(delete, cwd=ROOT, capture_output=True).returncode:
            print(f"Could not delete the temporary branch {branch} on origin.", file=sys.stderr)
    if state["conclusion"] != "success":
        raise RecordError(f"Recording ended with {state['conclusion']}. See {url}")
    return run_id


def main() -> int:
    try:
        if run("git", "status", "--porcelain"):
            raise RecordError("Commit your changes first. CI records the last commit, not the working tree.")
        run_id = record(run("git", "rev-parse", "HEAD"))
        with tempfile.TemporaryDirectory() as artifact:
            run_patiently("gh", "run", "download", run_id, "--name", ARTIFACT, "--dir", artifact)
            # The artifact holds every baseline, so one that is missing from it was retired.
            shutil.rmtree(ROOT / BASELINES)
            shutil.copytree(artifact, ROOT / BASELINES)
        changed = run("git", "status", "--porcelain", "--untracked-files=all", "--", BASELINES).splitlines()
    except RecordError as error:
        print(error, file=sys.stderr)
        return 1
    if changed:
        print(f"{len(changed)} baselines changed in {BASELINES}. Review and commit them.")
    else:
        print("The baselines already match. If the visual baseline check fails, add the no-golden-change label.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
