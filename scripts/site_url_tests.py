import json
from html.parser import HTMLParser
from pathlib import Path
import shutil
import tempfile
import unittest

import sync_site_urls


class Canonicals(HTMLParser):
    def __init__(self, text):
        super().__init__()
        self.urls = []
        self.feed(text)

    def handle_starttag(self, tag, attributes):
        attrs = dict(attributes)
        if tag == "link" and attrs.get("rel") == "canonical":
            self.urls.append(attrs.get("href"))


class SiteUrlTests(unittest.TestCase):
    def setUp(self):
        self.root = sync_site_urls.ROOT
        self.contract = sync_site_urls.load_contract(self.root)
        self.origin = self.contract["origin"]
        self.routes = [self.contract["home"], *self.contract["privacy"].values()]

    def fixture(self, root):
        files = set(sync_site_urls.outputs(self.root, self.contract)) | {
            "config/site-urls.json",
            "docs/github-pages-redirect/index.html", "docs/github-pages-redirect/404.html",
        }
        for relative in files:
            destination = root / relative
            destination.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(self.root / relative, destination)

    def test_all_checked_in_consumers_agree(self):
        self.assertEqual([], sync_site_urls.sync(self.root))
        for route in self.contract["privacy"].values():
            stub = self.root / ("docs/github-pages-redirect" + route + ".html")
            self.assertEqual([self.origin + route], Canonicals(stub.read_text()).urls)

    def test_check_mode_detects_drift_without_modifying_files(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.fixture(root)
            relative = "docs/github-pages-redirect/privacy/ru/privacy.html"
            path = root / relative
            stale = path.read_text().replace(self.origin + self.contract["privacy"]["ru"],
                    self.origin + self.contract["privacy"]["ru"] + ".html")
            path.write_text(stale)
            self.assertIn(relative, sync_site_urls.sync(root))
            self.assertEqual(stale, path.read_text())
            sync_site_urls.sync(root, write=True)
            self.assertEqual([], sync_site_urls.sync(root))

    def test_external_origin_is_rejected_before_writing(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.fixture(root)
            contract = dict(self.contract, origin="https://evil.example")
            (root / "config/site-urls.json").write_text(json.dumps(contract))
            before = (root / "docs/github-pages-redirect/index.html").read_bytes()
            with self.assertRaises(ValueError):
                sync_site_urls.sync(root, write=True)
            self.assertEqual(before, (root / "docs/github-pages-redirect/index.html").read_bytes())

    def test_encoded_external_or_html_contract_paths_are_rejected(self):
        for invalid in ["/privacy/ru/privacy.html", "/privacy/ru/%70rivacy", "/privacy/ru/../privacy",
                        "https://evil.example/policy", "/privacy/ru/privacy?x=1", "/privacy/en/privacy",
                        "/privacy/ru/a\\b", "/privacy/ru/политика"]:
            with self.subTest(path=invalid), tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                (root / "config").mkdir()
                contract = dict(self.contract, privacy=dict(self.contract["privacy"], ru=invalid))
                (root / "config/site-urls.json").write_text(json.dumps(contract))
                with self.assertRaises(ValueError):
                    sync_site_urls.load_contract(root)


if __name__ == "__main__":
    unittest.main()
