"""Offline regression tests for dependency-license metadata retrieval."""
import io
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from urllib.error import HTTPError

import audit_dependency_licenses as audit


class LicenseAuditTests(unittest.TestCase):
    def setUp(self):
        self.coordinate = audit.Coordinate("org.example", "module", "1.0")
        self.pom = b"<project><licenses><license><name>MIT</name></license></licenses></project>"

    def test_exact_gradle_cache_pom_avoids_http(self):
        with tempfile.TemporaryDirectory() as directory, patch.dict(os.environ, {"GRADLE_USER_HOME": directory}):
            path = Path(directory) / "caches/modules-2/files-2.1/org.example/module/1.0/hash/module-1.0.pom"
            path.parent.mkdir(parents=True)
            path.write_bytes(self.pom)
            with patch.object(audit, "fetch_bytes") as remote:
                result = audit.audit_one(self.coordinate)
            remote.assert_not_called()
            self.assertEqual(result.licenses[0].spdx, "MIT")
            self.assertTrue(result.pom_url.startswith("file:"))

    def test_repository_order_and_missing_pom_fallback(self):
        with patch.object(audit, "cached_pom", return_value=None), patch.object(
            audit, "fetch_bytes", side_effect=[HTTPError("url", 404, "Missing", {}, None), self.pom]
        ) as remote:
            audit.fetch_pom(self.coordinate)
            self.assertTrue(remote.call_args_list[0].args[0].startswith(audit.MAVEN_CENTRAL))
            self.assertTrue(remote.call_args_list[1].args[0].startswith(audit.GOOGLE_MAVEN))
        with patch.object(audit, "cached_pom", return_value=None), patch.object(audit, "fetch_bytes", return_value=self.pom) as remote:
            audit.fetch_pom(audit.Coordinate("androidx.core", "core", "1.0"))
            self.assertTrue(remote.call_args.args[0].startswith(audit.GOOGLE_MAVEN))

    def test_429_honors_retry_after(self):
        error = HTTPError("url", 429, "Too Many Requests", {"Retry-After": "25"}, None)
        with patch.object(audit.urllib.request, "urlopen", side_effect=[error, io.BytesIO(self.pom)]), patch.object(audit.time, "sleep") as sleep:
            self.assertEqual(audit.fetch_bytes("https://example.invalid/module.pom"), self.pom)
            sleep.assert_called_once_with(25.0)

    def test_persistent_rate_limit_still_fails_closed(self):
        error = HTTPError("url", 429, "Too Many Requests", {}, None)
        with patch.object(audit, "cached_pom", return_value=None), patch.object(audit.urllib.request, "urlopen", side_effect=error), patch.object(audit.time, "sleep"):
            result = audit.audit_one(self.coordinate)
        self.assertIn("429", result.error)
        with tempfile.TemporaryDirectory() as directory:
            self.assertEqual(audit.write_report([result], Path(directory) / "report.md"), (1, 1))

    def test_unrecognized_license_still_fails_closed(self):
        with patch.object(audit, "fetch_pom", return_value=(b"<project><licenses><license><name>Unknown</name></license></licenses></project>", "fixture")):
            result = audit.audit_one(self.coordinate)
        with tempfile.TemporaryDirectory() as directory:
            self.assertEqual(audit.write_report([result], Path(directory) / "report.md"), (1, 1))


if __name__ == "__main__":
    unittest.main()
