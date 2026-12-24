import contextlib
import io
import json
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import record_screenshots
from record_screenshots import ARTIFACT, ATTEMPTS, BASELINES, ROOT, WORKFLOW, main


REAL_RUN = subprocess.run


class RecordScreenshotsTest(unittest.TestCase):
    """Runs against a real repository and origin. Only the GitHub CLI is simulated."""

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.checkout = Path(directory.name) / "checkout"
        self.origin = Path(directory.name) / "origin.git"
        self.baselines = self.checkout / BASELINES
        self.baselines.mkdir(parents=True)
        (self.baselines / "changed.png").write_text("old")
        (self.baselines / "retired.png").write_text("old")
        self.git("init", "--quiet")
        self.git("init", "--quiet", "--bare", str(self.origin))
        self.git("remote", "add", "origin", str(self.origin))
        self.git("add", ".")
        self.git("commit", "--quiet", "-m", "baselines")

        self.conclusion = "success"
        self.failures = {"view": 0, "download": 0}
        self.recorded_commits = []
        for name, value in {"ROOT": self.checkout, "POLL_SECONDS": 0}.items():
            patch = mock.patch.object(record_screenshots, name, value)
            patch.start()
            self.addCleanup(patch.stop)
        patch = mock.patch.object(subprocess, "run", self.run_with_fake_gh)
        patch.start()
        self.addCleanup(patch.stop)

    def git(self, *args):
        identity = ["-c", "user.name=CI test", "-c", "user.email=ci@example.invalid", "-c", "commit.gpgSign=false"]
        result = REAL_RUN(["git", *identity, *args], cwd=self.checkout, check=True, capture_output=True, text=True)
        return result.stdout.strip()

    def run_with_fake_gh(self, command, **kwargs):
        if command[0] != "gh":
            return REAL_RUN(command, **kwargs)
        if self.failures.get(command[2], 0):
            self.failures[command[2]] -= 1
            return subprocess.CompletedProcess(command, 1, stdout="", stderr="connection reset")
        output = ""
        if command[1:3] == ("workflow", "run"):
            branch = command[command.index("--ref") + 1]
            self.recorded_commits.append(self.git("ls-remote", "origin", f"refs/heads/{branch}").split()[0])
            output = "https://github.com/owner/repo/actions/runs/42\n"
        elif command[1:3] == ("run", "view"):
            output = json.dumps({"status": "completed", "conclusion": self.conclusion})
        elif command[1:3] == ("run", "download"):
            artifact = Path(command[command.index("--dir") + 1])
            (artifact / "changed.png").write_text("new")
            (artifact / "added.png").write_text("new")
        return subprocess.CompletedProcess(command, 0, stdout=output, stderr="")

    def record(self):
        with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            return main()

    def baseline_contents(self):
        return {path.name: path.read_text() for path in self.baselines.iterdir()}

    def test_the_working_tree_gets_exactly_the_baselines_ci_recorded(self):
        self.assertEqual(0, self.record())
        self.assertEqual([self.git("rev-parse", "HEAD")], self.recorded_commits)
        self.assertEqual({"changed.png": "new", "added.png": "new"}, self.baseline_contents())
        self.assertEqual("", self.git("ls-remote", "origin"))

    def test_a_failed_recording_keeps_the_baselines(self):
        self.conclusion = "failure"
        self.assertEqual(1, self.record())
        self.assertEqual({"changed.png": "old", "retired.png": "old"}, self.baseline_contents())
        self.assertEqual("", self.git("ls-remote", "origin"))

    def test_a_short_network_drop_does_not_abandon_the_recording(self):
        self.failures = {"view": 3, "download": 3}
        self.assertEqual(0, self.record())
        self.assertEqual(1, len(self.recorded_commits))
        self.assertEqual({"changed.png": "new", "added.png": "new"}, self.baseline_contents())

    def test_a_lasting_failure_ends_the_script_and_keeps_the_baselines(self):
        for step in ("view", "download"):
            with self.subTest(step):
                self.failures = {step: ATTEMPTS}
                self.assertEqual(1, self.record())
                self.assertEqual({"changed.png": "old", "retired.png": "old"}, self.baseline_contents())
                self.assertEqual("", self.git("ls-remote", "origin"))

    def test_uncommitted_changes_are_refused_because_ci_would_not_render_them(self):
        (self.checkout / "Screen.kt").write_text("edited")
        self.assertEqual(1, self.record())
        self.assertEqual([], self.recorded_commits)

    def test_the_workflow_uploads_the_artifact_the_script_downloads(self):
        workflow = (ROOT / ".github/workflows" / WORKFLOW).read_text(encoding="utf-8")
        self.assertIn(f"name: {ARTIFACT}\n", workflow)
        self.assertIn(f"path: {BASELINES}/\n", workflow)


if __name__ == "__main__":
    unittest.main()
