"""Regression tests for CI routing, gate failure handling, and NuGet audit evidence."""
import contextlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import audit_nuget
import ci_changes
import ci_gate
import gradle_ci_retry
import parse_android_instrumentation


class RoutingTests(unittest.TestCase):
    def test_windows_only_does_not_select_android(self):
        self.assertEqual(ci_changes.classify(["windows/BluetoothDisable.Core/Models/Radio.cs"]), (False, True))

    def test_android_only_does_not_select_windows(self):
        self.assertEqual(ci_changes.classify(["app/src/main/Example.kt"]), (True, False))

    def test_windows_workflow_and_audit(self):
        self.assertEqual(ci_changes.classify([".github/workflows/windows.yml", "scripts/audit_nuget.py"]), (False, True))

    def test_android_build_scripts(self):
        self.assertEqual(ci_changes.classify(["gradle/libs.versions.toml", "scripts/run_android_tests.sh"]), (True, False))
        self.assertEqual(ci_changes.classify(["scripts/ci_prepare_gradle.sh", ".github/actions/use-gradle-distribution/action.yml"]), (True, False))

    def test_docs_and_site_do_not_select_platforms(self):
        self.assertEqual(ci_changes.classify(["windows/README.md", "docs/pages/worker.js", "wrangler.jsonc"]), (False, False))

    def test_shared_or_unknown_paths_select_both(self):
        for path in [".gitignore", "scripts/ci_changes.py", "future-platform/main.rs"]:
            with self.subTest(path=path):
                self.assertEqual(ci_changes.classify([path]), (True, True))

    def test_mixed_diff(self):
        self.assertEqual(ci_changes.classify(["app/a.kt", "windows/a.cs"]), (True, True))

    def test_platform_change_after_many_docs_is_not_truncated(self):
        self.assertEqual(ci_changes.classify([f"docs/{i}.md" for i in range(3500)] + ["windows/a.cs"]), (False, True))

    def test_git_diff_includes_deletion_and_rename_paths(self):
        with tempfile.TemporaryDirectory() as directory:
            def git(*args):
                return subprocess.check_output(["git", "-C", directory, *args], stderr=subprocess.DEVNULL).decode().strip()
            git("init"); git("config", "user.name", "CI test"); git("config", "user.email", "ci@example.invalid")
            root = Path(directory); (root / "windows").mkdir(); (root / "docs").mkdir()
            (root / "windows/radio.cs").write_text("old source")
            git("add", "."); git("commit", "-m", "base"); base = git("rev-parse", "HEAD")
            (root / "windows/radio.cs").rename(root / "docs/radio.md")
            git("add", "-A"); git("commit", "-m", "move"); head = git("rev-parse", "HEAD")
            original = ci_changes.git
            with patch.object(ci_changes, "git", side_effect=lambda *args: subprocess.check_output(["git", "-C", directory, *args])):
                paths = ci_changes.changed_paths("push", {"before": base, "after": head})
            self.assertCountEqual(paths, ["windows/radio.cs", "docs/radio.md"])
            self.assertEqual(ci_changes.classify(paths), (False, True))

    def test_scaffold_inventory_and_incomplete_solution(self):
        with tempfile.TemporaryDirectory() as directory:
            old = os.getcwd()
            try:
                os.chdir(directory)
                with patch.object(ci_changes, "git", return_value=b"windows/installer/.gitkeep\0"):
                    self.assertFalse(ci_changes.windows_available())
                with patch.object(ci_changes, "git", return_value=b"windows/App/Radio.cs\0"):
                    with self.assertRaises(ValueError): ci_changes.windows_available()
            finally:
                os.chdir(old)



class WorkflowConcurrencyTests(unittest.TestCase):
    def test_main_push_is_unique_and_pr_superseded_runs_cancel(self):
        workflow = (Path(__file__).resolve().parents[1] / ".github/workflows/ci.yml").read_text()
        self.assertIn(
            "group: platform-ci-${{ github.event_name }}-${{ github.event_name == 'pull_request' && github.event.pull_request.number || github.sha }}",
            workflow,
        )
        self.assertIn(
            "cancel-in-progress: ${{ github.event_name == 'pull_request' }}",
            workflow,
        )
        # Required CI Gate still applies to every PR and main push.
        self.assertIn("name: CI Gate", workflow)
        self.assertIn("if: always()", workflow)


class CodeQLConfigurationTests(unittest.TestCase):
    def test_both_platforms_keep_extended_queries_manual_build_and_stable_categories(self):
        workflow = (Path(__file__).resolve().parents[1] / ".github/workflows/codeql.yml").read_text()
        android, windows = workflow.split("  analyze:\n", 1)[1].split("  windows:\n", 1)
        for job, language in ((android, "java-kotlin"), (windows, "csharp")):
            with self.subTest(language=language):
                self.assertIn(f"languages: {language}", job)
                self.assertIn("build-mode: manual", job)
                self.assertIn("queries: security-and-quality", job)
                self.assertIn(f"category: /language:{language}", job)
                self.assertIn("persist-credentials: false", job)
                self.assertIn("security-events: write", job)
                self.assertNotIn("continue-on-error:", job)
                self.assertNotIn("disable-default-queries:", job)
                self.assertNotIn("paths-ignore:", job)
        self.assertEqual(ci_changes.classify([".github/workflows/codeql.yml"]), (True, True))


class ReleaseTagTests(unittest.TestCase):
    def test_release_workflows_accept_two_to_six_numeric_components(self):
        root = Path(__file__).resolve().parents[1] / ".github/workflows"
        for filename, variable, prefix in (
            ("release.yml", "RELEASE_TAG", "v"),
            ("version-check.yml", "VERSION_NAME", ""),
        ):
            workflow = (root / filename).read_text()
            guards = [line.strip() for line in workflow.splitlines()
                      if line.strip().startswith(f'[[ "${variable}" =~ ')]
            self.assertEqual(len(guards), 2 if filename == "release.yml" else 1)
            for name, accepted in (
                ("1.6", True), ("1.6.4", True), ("1.6.4.2", True),
                ("1.6.4.2.1", True), ("1.6.4.2.1.3", True),
                ("999999.999999.999999.999999.999999.999999", True),
                ("1", False), ("1.6.4.2.1.3.7", False),
                ("1000000.1", False), ("1.6.4-beta", False),
                ("1.6.4.2-rc", False), ("1.6.x.2", False),
                ("1..4.2", False), ("1.6.4.", False),
                ("1.6.4.2 ", False), ("١.٢", False), ("", False),
            ):
                for guard in guards:
                    with self.subTest(workflow=filename, version=name, guard=guard):
                        result = subprocess.run(
                            ["bash", "-c", guard],
                            env={**os.environ, variable: prefix + name},
                            check=False,
                        )
                        self.assertEqual(result.returncode == 0, accepted)
            invalid_prefix = "1.6.4.2" if prefix else "v1.6.4.2"
            for guard in guards:
                self.assertNotEqual(subprocess.run(
                    ["bash", "-c", guard],
                    env={**os.environ, variable: invalid_prefix},
                    check=False,
                ).returncode, 0)


class PublicBuildTests(unittest.TestCase):
    def test_release_secrets_not_passed_to_compatibility_workflows(self):
        root = Path(__file__).resolve().parents[1]
        workflow = (root / ".github/workflows/ci.yml").read_text()
        android_jobs = workflow.split("  android_pr:\n", 1)[1].split("  windows:\n", 1)[0]
        self.assertNotIn("secrets:", android_jobs)
        self.assertNotIn("RELEASE_KEYSTORE_BASE64", android_jobs)
        self.assertIn("github.event_name == 'push'", android_jobs)
        compat = (root / ".github/workflows/android-full-compat.yml").read_text()
        self.assertNotIn("secrets.", compat)
        self.assertIn("testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest", compat)
        pr = (root / ".github/workflows/android-ci.yml").read_text()
        self.assertIn("assembleRelease", pr)
        self.assertIn("scripts/verify-public-apks.py", pr)
        self.assertIn("scripts/verify_update_release_apk.py", pr)

    def test_retired_variant_and_deploy_sources_are_absent(self):
        root = Path(__file__).resolve().parents[1]
        for path in ("app/src/internal", "app/src/testInternal", "app/src/standard",
                     "cloudflare/internal-config", ".github/workflows/internal-release.yml",
                     ".github/workflows/test-config.yml"):
            self.assertFalse((root / path).exists(), path)
        gradle = (root / "app/build.gradle.kts").read_text()
        for marker in ('create("internal")', 'INTERNAL_VERSION_CODE', 'internalImplementation'):
            self.assertNotIn(marker, gradle)
        for filename in ("android-ci.yml", "android-full-compat.yml"):
            workflow = (root / ".github/workflows" / filename).read_text()
            for marker in ("assembleInternal", "lintInternal", "testInternalUnitTest"):
                self.assertNotIn(marker, workflow)

    def test_certificate_helper_is_shared_by_public_verifiers(self):
        root = Path(__file__).resolve().parents[1] / "scripts"
        for name in ("android_updates.py", "verify_update_release_apk.py"):
            self.assertIn("from apk_certificates import apk_certificates", (root / name).read_text())
        self.assertIn("if (!result.isVerified())", (root / "apk_certificates.py").read_text())


class GateTests(unittest.TestCase):
    def result(self, android=False, windows=False, event="pull_request"):
        tests = event != "schedule"
        result = {"changes": {"result": "success", "outputs": {
            "android": str(android).lower(), "windows": str(windows).lower(),
            "android_tests": str(android and tests).lower(), "windows_tests": str(windows and tests).lower()}}}
        selected = {"gradle_dist": android,
                    "android_pr": android and tests and event != "push",
                    "android_main": android and tests and event == "push", "windows": windows and tests,
                    "codeql": android or windows, "android_license": android, "windows_audit": windows,
                    "android_version": android and tests}
        result.update({k: {"result": "success" if v else "skipped"} for k, v in selected.items()})
        return result

    def evaluate(self, value, event="pull_request"):
        with contextlib.redirect_stdout(io.StringIO()): return ci_gate.evaluate(value, event)

    def test_every_valid_platform_combination_and_event(self):
        for android, windows in [(False, False), (True, False), (False, True), (True, True)]:
            for event in ["pull_request", "push", "schedule", "workflow_dispatch", "merge_group"]:
                with self.subTest(android=android, windows=windows, event=event):
                    self.assertFalse(self.evaluate(self.result(android, windows, event), event))

    def test_selected_failure_cancellation_or_skip_fails(self):
        for status in ["failure", "cancelled", "skipped", "missing"]:
            for job in ["windows", "windows_audit", "codeql"]:
                value = self.result(windows=True); value[job]["result"] = status
                with self.subTest(status=status, job=job): self.assertTrue(self.evaluate(value))

    def test_missing_or_failed_gradle_distribution_rejects_android_ci(self):
        for status in ["failure", "cancelled", "skipped", "missing"]:
            value = self.result(android=True)
            value["gradle_dist"]["result"] = status
            with self.subTest(status=status):
                self.assertTrue(self.evaluate(value))

    def test_detector_failure_fails_even_if_all_other_jobs_skip(self):
        value = self.result(); value["changes"]["result"] = "failure"
        self.assertTrue(self.evaluate(value))

    def test_missing_or_invalid_detector_flags_fail(self):
        value = self.result(); del value["changes"]["outputs"]["windows"]
        self.assertTrue(self.evaluate(value))

    def test_unrelated_job_running_is_not_accepted(self):
        value = self.result(windows=True); value["android_pr"]["result"] = "success"
        self.assertTrue(self.evaluate(value))


class NuGetTests(unittest.TestCase):
    def report(self, packages=None):
        return {"version": 1, "projects": [{"path": "App.csproj", "frameworks": [{
            "framework": "net10.0", "transitivePackages": packages or []}]}]}

    def test_valid_clean_report(self):
        self.assertEqual(audit_nuget.vulnerabilities(self.report()), [])

    def test_transitive_low_severity_also_fails(self):
        package = {"id": "Dependency", "resolvedVersion": "1.0", "vulnerabilities": [
            {"severity": "Low", "advisoryurl": "https://example.invalid/advisory"}]}
        self.assertEqual(len(audit_nuget.vulnerabilities(self.report([package]))), 1)

    def test_missing_or_wrong_schema_is_rejected(self):
        for value in [{}, {"version": 2, "projects": []}, {"version": 1, "projects": []}]:
            with self.assertRaises(ValueError): audit_nuget.vulnerabilities(value)

    def test_audit_source_error_cannot_look_clean(self):
        value = self.report(); value["logs"] = [{"level": "Error", "message": "Audit source unavailable"}]
        self.assertTrue(audit_nuget.vulnerabilities(value))

    def test_license_file_is_preserved_and_path_traversal_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory); (root / "LICENSE.txt").write_text("custom terms")
            spec = root / "package.nuspec"
            spec.write_text('<package><metadata><license type="file">LICENSE.txt</license></metadata></package>')
            text, file, review = audit_nuget.package_license(root)
            self.assertTrue(review); self.assertIn("SHA256", text); self.assertEqual(file, root / "LICENSE.txt")
            spec.write_text('<package><metadata><license type="file">../outside</license></metadata></package>')
            with self.assertRaises(ValueError): audit_nuget.package_license(root)

    def test_empty_license_metadata_fails(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory); (root / "p.nuspec").write_text('<package><metadata/></package>')
            with self.assertRaises(ValueError): audit_nuget.package_license(root)

    def test_complete_assets_inventory_contains_transitive_packages(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory); obj = root / "App/obj"; obj.mkdir(parents=True)
            (root / "App/App.csproj").write_text('<Project/>')
            cache = root / "cache"; package = cache / "dependency/1.0"; package.mkdir(parents=True)
            (package / "dependency.nuspec").write_text('<package><metadata><license type="expression">MIT</license></metadata></package>')
            (obj / "project.assets.json").write_text(json.dumps({"packageFolders": {str(cache): {}},
                "libraries": {"Dependency/1.0": {"type": "package", "path": "dependency/1.0"}}}))
            rows, reviews, problems = audit_nuget.inventory(root, root / "evidence")
            self.assertEqual(len(rows), 1); self.assertIn("Dependency/1.0", rows[0]); self.assertFalse(problems)


class AndroidInfrastructureTests(unittest.TestCase):
    def test_retry_only_dependency_rate_limits(self):
        self.assertTrue(gradle_ci_retry.should_retry(
            "Could not resolve artifact\nReceived status code 429 from server: Too Many Requests"))
        self.assertFalse(gradle_ci_retry.should_retry("There were failing tests\nHTTP 429"))
        self.assertFalse(gradle_ci_retry.should_retry("Could not resolve artifact\nHTTP 404"))
        self.assertFalse(gradle_ci_retry.should_retry("Could not resolve artifact\nHTTP 429\nThere were failing tests"))

    def test_gradle_console_option_is_not_duplicated(self):
        for args in (["testDebugUnitTest"], [":app:dependencies", "--console=plain"],
                     ["--console", "plain", ":app:dependencies"]):
            with self.subTest(args=args):
                command = gradle_ci_retry.gradle_command(args)
                self.assertEqual(command[0], "./gradlew")
                self.assertEqual(sum(arg == "--console" or arg.startswith("--console=")
                                     for arg in command), 1)
                self.assertEqual(command[-len(args):], args)

    def raw_result(self, code=0, total=1):
        fields = ("INSTRUMENTATION_STATUS: class=ExampleTest\n"
                  "INSTRUMENTATION_STATUS: test=example\n"
                  f"INSTRUMENTATION_STATUS: numtests={total}\n")
        return (fields + "INSTRUMENTATION_STATUS_CODE: 1\n" + fields
                + f"INSTRUMENTATION_STATUS_CODE: {code}\n"
                + "INSTRUMENTATION_RESULT: stream=\nOK (1 test)\nINSTRUMENTATION_CODE: -1\n")

    def test_prebuilt_instrumentation_report_and_failures(self):
        with tempfile.TemporaryDirectory() as directory:
            output = Path(directory) / "TEST-instrumentation.xml"
            for code, expected in ((0, (0, 1)), (-2, (1, 1)), (-4, (0, 0))):
                cases = parse_android_instrumentation.parse(self.raw_result(code))
                self.assertEqual(parse_android_instrumentation.write_report(cases, output), expected)
                self.assertTrue(output.is_file())

    def test_incomplete_or_aborted_instrumentation_rejected(self):
        for log in ("", self.raw_result(total=2),
                    self.raw_result().replace("INSTRUMENTATION_CODE: -1", ""),
                    self.raw_result() + "INSTRUMENTATION_FAILED: crash"):
            with self.subTest(log=log):
                with self.assertRaises(ValueError):
                    parse_android_instrumentation.parse(log)

    def test_both_matrices_use_prebuilt_apks_and_keep_all_apis(self):
        root = Path(__file__).resolve().parents[1]
        for filename in ("android-ci.yml", "android-full-compat.yml"):
            workflow = (root / ".github/workflows" / filename).read_text()
            build, matrix = workflow.split("  instrumented-tests:\n", 1)
            self.assertIn("assembleDebugAndroidTest", build)
            self.assertIn("name: android-instrumentation-apks", build)
            self.assertIn("needs: build", matrix)
            self.assertIn("name: android-instrumentation-apks", matrix)
            self.assertIn("run_prebuilt_android_tests.sh", matrix)
            self.assertNotIn("setup-gradle", matrix)
            self.assertNotIn("gradlew", matrix)
            for api in range(26, 37):
                self.assertIn(f"api-level: {api}\n", matrix)

    def test_device_requirements_verified_range_matches_both_android_matrices(self):
        root = Path(__file__).resolve().parents[1]
        requirements = (root / "app/src/main/java/com/pulse/bluetoothdisable/diagnostics/DeviceRequirements.kt").read_text()
        gradle = (root / "app/build.gradle.kts").read_text()
        last = re.search(r"\bLAST_VERIFIED_API\s*=\s*(\d+)\b", requirements)
        minimum = re.search(r"\bminSdk\s*=\s*(\d+)\b", gradle)
        self.assertIsNotNone(last, "DeviceRequirements must declare its last verified major API")
        self.assertIsNotNone(minimum, "Gradle must declare minSdk")
        expected = set(range(int(minimum.group(1)), int(last.group(1)) + 1))
        self.assertTrue(expected, "The verified Android API range must not be empty")
        # A minor SDK image such as '37.2' still reports SDK_INT == 37.
        entry = re.compile(
            r"^[ \t]*-[ \t]+api-level:[ \t]*(?P<quote>['\"]?)"
            r"(?P<major>[0-9]+)(?:\.[0-9]+)?(?P=quote)[ \t]*(?:#.*)?$",
            re.MULTILINE,
        )
        for filename in ("android-ci.yml", "android-full-compat.yml"):
            with self.subTest(workflow=filename):
                workflow = (root / ".github/workflows" / filename).read_text()
                matrix = workflow.split("  instrumented-tests:\n", 1)[1].split("    steps:", 1)[0]
                actual = {int(match.group("major")) for match in entry.finditer(matrix)}
                self.assertSetEqual(
                    expected, actual,
                    f"{filename}: verify every major API from minSdk through LAST_VERIFIED_API; "
                    "review the compatibility bound whenever the emulator matrix changes",
                )


class ScreenshotTransferTests(unittest.TestCase):
    """Test transport handling without an Android emulator or real screenshots."""

    def run_capture(self, mode):
        script = Path(__file__).resolve().with_name("capture_about_previews.sh")
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for name in (
                "app/build/outputs/apk/debug/app-debug.apk",
                "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk",
            ):
                target = root / name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(b"mock apk")
            adb = root / "adb"
            adb.write_text(
                """#!/usr/bin/env python3
import os, struct, sys
from pathlib import Path
args = sys.argv[1:]
mode = os.environ["MOCK_ADB_MODE"]
with Path("adb-calls").open("a") as f:
    f.write(("instrument" if args[:3] == ["shell", "am", "instrument"] else args[0]) + "\\n")
if args[:3] == ["shell", "am", "instrument"]:
    print("FAILURES!!!" if mode == "test-failure" else "OK (2 tests)")
elif args[:3] == ["shell", "getprop", "sys.boot_completed"]:
    print("1")
elif args[0] == "exec-out":
    counter = Path("pull-count")
    count = int(counter.read_text()) + 1 if counter.exists() else 1
    counter.write_text(str(count))
    if mode == "offline" and count == 1 or mode == "always-offline":
        print("error: device offline", file=sys.stderr)
        sys.exit(255)
    if mode == "permission":
        print("run-as: permission denied", file=sys.stderr)
        sys.exit(1)
    if mode == "invalid":
        sys.stdout.buffer.write(b"not a PNG")
    else:
        sys.stdout.buffer.write(b"\\x89PNG\\r\\n\\x1a\\n" + b"\\0" * 8 +
                                struct.pack(">II", 1080, 2400) + b"\\0" * 4096)
""",
                encoding="utf-8",
            )
            adb.chmod(0o755)
            env = dict(os.environ, MOCK_ADB_MODE=mode, PATH=f"{root}{os.pathsep}{os.environ['PATH']}")
            result = subprocess.run(
                ["bash", str(script), "--prebuilt"],
                cwd=root, env=env, capture_output=True, text=True, timeout=30,
            )
            calls = (root / "adb-calls").read_text().splitlines()
            images = list((root / "app/build/about-previews").glob("*.png"))
            return result, calls, len(images)

    def test_screenshot_workflow_builds_before_emulator(self):
        workflow = (Path(__file__).resolve().parents[1] /
                    ".github/workflows/about-screen-screenshots.yml").read_text()
        self.assertLess(workflow.index("run: ./gradlew assembleDebug assembleDebugAndroidTest"),
                        workflow.index("uses: reactivecircus/android-emulator-runner"))
        self.assertIn("capture_about_previews.sh --prebuilt", workflow)

    def test_offline_transfer_recovers_without_rerunning_instrumentation(self):
        result, calls, images = self.run_capture("offline")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(images, 11)
        self.assertEqual(calls.count("exec-out"), 12)
        self.assertEqual(calls.count("wait-for-device"), 1)
        self.assertEqual(calls.count("install"), 2)
        self.assertEqual(calls.count("instrument"), 1)
        self.assertIn("ADB transfer interrupted", result.stderr)

    def test_permanent_offline_is_bounded(self):
        result, calls, images = self.run_capture("always-offline")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(calls.count("exec-out"), 3)
        self.assertEqual(calls.count("wait-for-device"), 2)
        self.assertEqual(images, 0)

    def test_permission_error_and_invalid_png_remain_failures(self):
        for mode, expected_pulls in (("permission", 1), ("invalid", 11)):
            with self.subTest(mode=mode):
                result, calls, _ = self.run_capture(mode)
                self.assertNotEqual(result.returncode, 0)
                self.assertEqual(calls.count("exec-out"), expected_pulls)
                self.assertEqual(calls.count("wait-for-device"), 0)

    def test_failed_instrumentation_does_not_transfer_images(self):
        result, calls, images = self.run_capture("test-failure")
        self.assertNotEqual(result.returncode, 0)
        self.assertNotIn("exec-out", calls)
        self.assertEqual(calls.count("instrument"), 1)
        self.assertEqual(images, 0)


if __name__ == "__main__":
    unittest.main()
